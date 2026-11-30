package io.github.dsyphr.translation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer

/**
 * Greedy IndicTrans2 decoder over the three exported ONNX graphs:
 *
 *   encoder_model.onnx          input_ids, attention_mask -> last_hidden_state
 *   decoder_model.onnx          step 0, no past
 *   decoder_with_past_model.onnx steps 1..N with the 4 KV tensors per layer
 *
 * The model's tokenizer expects a Devanagari-unified sequence, so the
 * preprocessor transliterates the relevant scripts to Devanagari before
 * encoding and back to the target script after decoding.
 */
class IndicTransEngine(
    private val direction: TranslationDirection,
    private val modelPaths: ModelPaths,
    intraOpThreads: Int = 2,
) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val options: OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(intraOpThreads.coerceAtLeast(1))
        setInterOpNumThreads(1)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }

    private val encoder: OrtSession
    private val decoder: OrtSession
    private val decoderWithPast: OrtSession
    private val srcTokenizer: BpeTokenizer
    private val tgtTokenizer: BpeTokenizer
    private val preprocessor = IndicPreprocessor()
    private val layerCount: Int

    init {
        val prefix = direction.id.replace('-', '_')
        srcTokenizer = BpeTokenizer.fromResources(prefix, "src")
        tgtTokenizer = BpeTokenizer.fromResources(prefix, "tgt")
        encoder = env.createSession(modelPaths.encoder.absolutePath, options)
        decoder = env.createSession(modelPaths.decoder.absolutePath, options)
        decoderWithPast = env.createSession(modelPaths.decoderWithPast.absolutePath, options)
        layerCount = (decoder.outputNames.size - 1) / 4
        require(layerCount > 0) { "Unexpected decoder graph: ${decoder.outputNames}" }
    }

    val directionId: String get() = direction.id

    fun translate(text: String, srcLang: String, tgtLang: String, maxNewTokens: Int = 128): String =
        translateWithConfidence(text, srcLang, tgtLang, maxNewTokens).text

    /**
     * Translate and return the decoder's mean/min token log-probability.
     * The score is only meaningful when [TranslationOutput.hasSignal] is true.
     */
    fun translateWithConfidence(
        text: String,
        srcLang: String,
        tgtLang: String,
        maxNewTokens: Int = 128,
    ): TranslationOutput = synchronized(this) {
        if (text.isBlank()) return TranslationOutput.certain("")

        val preprocessed = preprocessor.preprocess(text, srcLang, tgtLang)
        val srcTag = srcTokenizer.idOf(srcLang)
            ?: throw TranslationException("Unknown source language tag: $srcLang")
        val tgtTag = srcTokenizer.idOf(tgtLang)
            ?: throw TranslationException("Unknown target language tag: $tgtLang")

        var sourceIds = srcTokenizer.encode(preprocessed.body, intArrayOf(srcTag, tgtTag))
        if (sourceIds.size > MAX_SOURCE_TOKENS) {
            sourceIds = sourceIds.copyOf(MAX_SOURCE_TOKENS)
            sourceIds[MAX_SOURCE_TOKENS - 1] = srcTokenizer.eosId
        }

        val encoderIds =
            longTensor(sourceIds.map(Int::toLong).toLongArray(), longArrayOf(1, sourceIds.size.toLong()))
        val encoderMask = longTensor(
            LongArray(sourceIds.size) { 1L },
            longArrayOf(1, sourceIds.size.toLong()),
        )

        var encoderResult: OrtSession.Result? = null
        var previous: OrtSession.Result? = null
        try {
            encoderResult = encoder.run(
                mapOf("input_ids" to encoderIds, "attention_mask" to encoderMask),
            )
            val hidden = encoderResult.get(encoderOutputName()).get() as OnnxTensor

            var token = decoderStartId()
            val generated = ArrayList<Int>(maxNewTokens)
            var sumLogProb = 0.0
            var minLogProb = Float.MAX_VALUE
            var sumMargin = 0.0
            var minMargin = Float.MAX_VALUE
            var generatedCount = 0

            // Step 0: full encoder states, no cache.
            val firstInput = longTensor(longArrayOf(token.toLong()), longArrayOf(1, 1))
            var result = decoder.run(
                mapOf(
                    "input_ids" to firstInput,
                    "encoder_attention_mask" to encoderMask,
                    "encoder_hidden_states" to hidden,
                ),
            )
            firstInput.close()
            previous = result
            // The encoder hidden states are not needed after step 0.
            encoderResult.close()
            encoderResult = null

            var (nextId, nextLogProb, nextMargin) = argmaxWithLogProb(result.get("logits").get() as OnnxTensor)
            if (nextId != tgtTokenizer.eosId) {
                generated.add(nextId)
                sumLogProb += nextLogProb
                minLogProb = minOf(minLogProb, nextLogProb)
                sumMargin += nextMargin
                minMargin = minOf(minMargin, nextMargin)
                generatedCount++
                token = nextId

                // Steps 1..N: reuse the KV cache from the previous run.
                for (step in 1 until maxNewTokens) {
                    val tokenInput = longTensor(longArrayOf(token.toLong()), longArrayOf(1, 1))
                    val inputs = HashMap<String, OnnxTensor>(2 + layerCount * 4)
                    inputs["input_ids"] = tokenInput
                    inputs["encoder_attention_mask"] = encoderMask
                    for (i in 0 until layerCount) {
                        inputs["past_key_values.$i.decoder.key"] =
                            result.get("present.$i.decoder.key").get() as OnnxTensor
                        inputs["past_key_values.$i.decoder.value"] =
                            result.get("present.$i.decoder.value").get() as OnnxTensor
                        inputs["past_key_values.$i.encoder.key"] =
                            result.get("present.$i.encoder.key").get() as OnnxTensor
                        inputs["past_key_values.$i.encoder.value"] =
                            result.get("present.$i.encoder.value").get() as OnnxTensor
                    }
                    val next = decoderWithPast.run(inputs)
                    tokenInput.close()
                    result.close()
                    result = next
                    previous = result

                    val scored = argmaxWithLogProb(result.get("logits").get() as OnnxTensor)
                    nextId = scored.first
                    nextLogProb = scored.second
                    nextMargin = scored.third
                    if (nextId == tgtTokenizer.eosId) break
                    generated.add(nextId)
                    sumLogProb += nextLogProb
                    minLogProb = minOf(minLogProb, nextLogProb)
                    sumMargin += nextMargin
                    minMargin = minOf(minMargin, nextMargin)
                    generatedCount++
                    token = nextId
                }
            }

            val raw = tgtTokenizer.decode(generated.toIntArray(), skipSpecial = true)
            val output = preprocessor.postprocess(raw, tgtLang, preprocessed.placeholders)
            TranslationOutput(
                text = output,
                confidence = if (generatedCount > 0) (sumLogProb / generatedCount).toFloat() else 0f,
                minTokenConfidence = if (generatedCount > 0) minLogProb else 0f,
                margin = if (generatedCount > 0) (sumMargin / generatedCount).toFloat() else 0f,
                minMargin = if (generatedCount > 0) minMargin else 0f,
                tokens = generatedCount,
            )
        } finally {
            previous?.close()
            encoderResult?.close()
            encoderIds.close()
            encoderMask.close()
        }
    }

    private fun decoderStartId(): Int = srcTokenizer.decoderStartId

    private fun encoderOutputName(): String = encoder.outputNames.firstOrNull() ?: "last_hidden_state"

    private fun longTensor(values: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape)

    private fun argmaxWithLogProb(tensor: OnnxTensor): Triple<Int, Float, Float> {
        val buffer = tensor.floatBuffer
        val vocab = tensor.info.shape.last().toInt()
        val offset = buffer.limit() - vocab
        var best = 0
        var bestValue = -Float.MAX_VALUE
        var secondValue = -Float.MAX_VALUE
        for (i in 0 until vocab) {
            val value = buffer.get(offset + i)
            if (value > bestValue) {
                secondValue = bestValue
                bestValue = value
                best = i
            } else if (value > secondValue) {
                secondValue = value
            }
        }
        // log-softmax denominator, computed stably around the max logit.
        var sumExp = 0.0
        for (i in 0 until vocab) {
            sumExp += kotlin.math.exp((buffer.get(offset + i) - bestValue).toDouble())
        }
        val logProb = -kotlin.math.ln(sumExp).toFloat()
        return Triple(best, logProb, bestValue - secondValue)
    }

    override fun close() {
        runCatching { decoderWithPast.close() }
        runCatching { decoder.close() }
        runCatching { encoder.close() }
        runCatching { options.close() }
    }

    companion object {
        const val MAX_SOURCE_TOKENS = 256
    }
}
