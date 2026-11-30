package io.github.dsyphr.translation.xlit

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Files for the bundled IndicXlit en→Indic INT8 export. */
data class XlitPaths(val directory: File, val encoder: File, val decoder: File, val vocab: File) {
    fun isComplete(): Boolean = encoder.isFile && decoder.isFile && vocab.isFile
}

/**
 * Greedy en→Indic transliteration over the INT8 ONNX IndicXlit export.
 *
 * Graph contract (see docs/xlit.md):
 *  - encoder: `src` [1, S] → `cross_k`/`cross_v` [6, 1, 4, S, 64]
 *  - decoder: `token` [B, 1], `pos` [1], `self_k`/`self_v` [6, B, 4, T, 64],
 *    `cross_k`/`cross_v` → `logp` [B, V], `new_k`/`new_v` [6, B, 4, 1, 64]
 *
 * The encoder input is `__<lang>__` plus space-separated characters and a
 * trailing `</s>`; the decoder starts from `</s>` (fairseq's start token). The
 * trailing `</s>` matters: without it the model emits duplicated syllables.
 */
class IndicXlitEngine(paths: XlitPaths, intraOpThreads: Int = 2) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val options: OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(intraOpThreads.coerceAtLeast(1))
        setInterOpNumThreads(1)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }

    private val encoder: OrtSession
    private val decoder: OrtSession
    private val source: Map<String, Long>
    private val target: Map<Long, String>
    private val eos: Long
    private val unk: Long

    init {
        val (src, tgt) = parseVocab(paths.vocab)
        source = src
        target = tgt
        eos = source.getValue("</s>")
        unk = source.getValue("<unk>")
        encoder = env.createSession(paths.encoder.absolutePath, options)
        decoder = env.createSession(paths.decoder.absolutePath, options)
        require(encoder.inputNames.contains("src")) { "Unexpected encoder graph: ${encoder.inputNames}" }
        require(decoder.outputNames.contains("logp")) { "Unexpected decoder graph: ${decoder.outputNames}" }
    }

    /** Transliterate one lower-case-able word into [lang] (ISO 639-1). */
    fun transliterate(word: String, lang: String, maxSteps: Int = 40): String = synchronized(this) {
        val clean = word.trim()
        if (clean.isEmpty()) return ""
        val tag = "__${lang.lowercase()}__"
        if (!source.containsKey(tag)) return clean

        val ids = ArrayList<Long>(clean.length + 3)
        ids += source.getValue(tag)
        for (ch in clean.lowercase()) {
            val token = ch.toString()
            if (source.containsKey(token)) ids += source.getValue(token) else ids += unk
        }
        // Fairseq's encoder expects the end-of-sequence token in the input.
        ids += eos

        val (crossKValues, crossVValues) = encoder.run(
            mapOf("src" to longTensor(ids.toLongArray(), longArrayOf(1, ids.size.toLong()))),
        ).use { enc ->
            flatten(enc.get("cross_k").orElseThrow().value) to
                flatten(enc.get("cross_v").orElseThrow().value)
        }

        val crossK =
            floatTensor(
                crossKValues,
                longArrayOf(LAYERS.toLong(), 1L, HEADS.toLong(), ids.size.toLong(), HEAD_DIM.toLong()),
            )
        val crossV =
            floatTensor(
                crossVValues,
                longArrayOf(LAYERS.toLong(), 1L, HEADS.toLong(), ids.size.toLong(), HEAD_DIM.toLong()),
            )
        try {
            var selfK = FloatArray(0)
            var selfV = FloatArray(0)
            var length = 0L
            var token = eos
            val out = StringBuilder()
            repeat(maxSteps) { step ->
                val inputs = HashMap<String, OnnxTensor>()
                try {
                    inputs["token"] = longTensor(longArrayOf(token), longArrayOf(1, 1))
                    inputs["pos"] = longTensor(longArrayOf(step.toLong()), longArrayOf(1))
                    inputs["self_k"] =
                        floatTensor(selfK, longArrayOf(LAYERS.toLong(), 1L, HEADS.toLong(), length, HEAD_DIM.toLong()))
                    inputs["self_v"] =
                        floatTensor(selfV, longArrayOf(LAYERS.toLong(), 1L, HEADS.toLong(), length, HEAD_DIM.toLong()))
                    inputs["cross_k"] = crossK
                    inputs["cross_v"] = crossV

                    decoder.run(inputs).use { result ->
                        val scores = flatten(result.get("logp").orElseThrow().value)
                        val next = scores.indices.maxBy { scores[it] }.toLong()
                        if (next == eos) return@synchronized out.toString()
                        target[next]?.let(out::append)
                        token = next

                        // `new_k`/`new_v` are the full updated cache, not just
                        // the new timestep.
                        selfK = flatten(result.get("new_k").orElseThrow().value)
                        selfV = flatten(result.get("new_v").orElseThrow().value)
                        length = selfK.size.toLong() / (LAYERS * HEADS * HEAD_DIM)
                    }
                } finally {
                    // cross_k/cross_v are owned by this function.
                    inputs.filterKeys { it != "cross_k" && it != "cross_v" }.values.forEach { it.close() }
                }
            }
            out.toString()
        } finally {
            crossK.close()
            crossV.close()
        }
    }

    override fun close() {
        encoder.close()
        decoder.close()
        options.close()
    }

    private fun parseVocab(file: File): Pair<Map<String, Long>, Map<Long, String>> {
        val source = LinkedHashMap<String, Long>()
        val target = LinkedHashMap<Long, String>()
        var srcIndex = 0L
        var tgtIndex = 0L
        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val side = line.substring(0, tab)
                val token = line.substring(tab + 1)
                if (side == "s") source[token] = srcIndex++ else target[tgtIndex++] = token
            }
        }
        return source to target
    }

    private fun longTensor(values: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape)

    private fun floatTensor(values: FloatArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(values), shape)

    private fun flatten(value: Any?): FloatArray {
        val values = ArrayList<Float>()
        fun walk(node: Any?) {
            when (node) {
                is FloatArray -> for (item in node) values += item
                is Array<*> -> for (item in node) walk(item)
                is Float -> values += node
                is Number -> values += node.toFloat()
            }
        }
        walk(value)
        return values.toFloatArray()
    }

    private companion object {
        const val LAYERS = 6
        const val HEADS = 4
        const val HEAD_DIM = 64
    }
}
