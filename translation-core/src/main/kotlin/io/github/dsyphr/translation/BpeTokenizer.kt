package io.github.dsyphr.translation

import java.io.File
import java.io.InputStream
import java.text.Normalizer
import java.util.Properties

/**
 * Pure-Kotlin SentencePiece BPE tokenizer for IndicTrans2.
 *
 * The exported Hugging Face tokenizers use:
 *   - an `nmt_nfkc` normalizer (we use java.text.Normalizer NFKC, verified to
 *     match on the model's vocabulary/script ranges),
 *   - a `Metaspace` pre-tokenizer with replacement U+2581 and
 *     `prepend_scheme = "always"`,
 *   - BPE merges ranked by their position in `model.merges`,
 *   - an appended `</s>` token.
 *
 * Language tags are matched as added tokens by the caller and passed as
 * [leadingIds], exactly like `translate.py` does.
 */
class BpeTokenizer private constructor(
    private val idToToken: Array<String?>,
    private val tokenToId: Map<String, Int>,
    private val mergeRank: Map<Pair<String, String>, Int>,
    private val addedTokens: Map<String, Int>,
    val dictSize: Int,
    val unkId: Int,
    val eosId: Int,
    val padId: Int,
    val bosId: Int,
    val decoderStartId: Int,
    private val replacement: String,
    private val prependAlways: Boolean,
) {
    private val specialTokens = setOf("<s>", "<pad>", "</s>", "<unk>")

    fun idOf(token: String): Int? = addedTokens[token] ?: tokenToId[token]

    /**
     * Encode [text] and add [leadingIds] (source/target language tags) before
     * the BPE pieces.  A trailing EOS is appended.
     */
    fun encode(text: String, leadingIds: IntArray = IntArray(0)): IntArray {
        val normalized = normalize(text)
        val words = metaspaceWords(normalized)
        val out = ArrayList<Int>(leadingIds.size + text.length / 3 + 2)
        leadingIds.forEach(out::add)
        for (word in words) {
            val pieces = bpe(word)
            for (piece in pieces) {
                val id = tokenToId[piece] ?: unkId
                out.add(if (id in 0 until dictSize) id else unkId)
            }
        }
        out.add(eosId)
        return out.toIntArray()
    }

    /** Decode ids, dropping special tokens by default. */
    fun decode(ids: IntArray, skipSpecial: Boolean = true): String {
        val sb = StringBuilder()
        for (id in ids) {
            if (id < 0 || id >= idToToken.size) continue
            val token = idToToken[id] ?: continue
            if (skipSpecial && token in specialTokens) continue
            sb.append(token)
        }
        var text = sb.toString().replace(replacement, " ")
        if (prependAlways && text.startsWith(" ")) text = text.substring(1)
        return text.trim()
    }

    private fun normalize(text: String): String {
        var s = Normalizer.normalize(text, Normalizer.Form.NFKC)
        s = s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ')
        return s
    }

    private fun metaspaceWords(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        var s = text.replace(' ', replacement[0])
        if (prependAlways && !s.startsWith(replacement)) s = replacement + s
        return s.split(replacement).asSequence()
            .filter { it.isNotEmpty() }
            .map { replacement + it }
            .toList()
    }

    private fun bpe(word: String): List<String> {
        var pieces = word.codePoints().toArray().map { String(Character.toChars(it)) }
        if (pieces.size < 2) return pieces
        while (true) {
            var bestRank = Int.MAX_VALUE
            var bestAt = -1
            for (i in 0 until pieces.size - 1) {
                val rank = mergeRank[pieces[i] to pieces[i + 1]] ?: continue
                if (rank < bestRank) {
                    bestRank = rank
                    bestAt = i
                }
            }
            if (bestAt < 0) return pieces
            val a = pieces[bestAt]
            val b = pieces[bestAt + 1]
            val merged = ArrayList<String>(pieces.size)
            var i = 0
            while (i < pieces.size) {
                if (i < pieces.size - 1 && pieces[i] == a && pieces[i + 1] == b) {
                    merged.add(a + b)
                    i += 2
                } else {
                    merged.add(pieces[i])
                    i++
                }
            }
            pieces = merged
        }
    }

    companion object {
        fun fromResources(prefix: String, side: String): BpeTokenizer {
            val loader = BpeTokenizer::class.java.classLoader
                ?: throw TranslationException("No class loader available")
            fun open(name: String): InputStream =
                loader.getResourceAsStream("it2/$prefix/$side.$name")
                    ?: throw TranslationException("Missing tokenizer asset it2/$prefix/$side.$name")
            return fromStreams(
                open("properties"),
                open("vocab.tsv"),
                open("merges.tsv"),
                open("added.tsv"),
            )
        }

        fun fromDirectory(directory: File, side: String): BpeTokenizer {
            fun open(name: String): InputStream {
                val file = File(directory, "$side.$name")
                if (!file.isFile) throw TranslationException("Missing tokenizer asset ${file.path}")
                return file.inputStream().buffered()
            }
            return fromStreams(
                open("properties"),
                open("vocab.tsv"),
                open("merges.tsv"),
                open("added.tsv"),
            )
        }

        fun fromStreams(
            propertiesStream: InputStream,
            vocabStream: InputStream,
            mergesStream: InputStream,
            addedStream: InputStream,
        ): BpeTokenizer {
            val props = Properties().apply {
                propertiesStream.reader(Charsets.UTF_8).use { load(it) }
            }
            val dictSize = props.getProperty("dict_size")?.toIntOrNull()
                ?: throw TranslationException("tokenizer properties missing dict_size")
            val unkId = props.getProperty("unk_id")?.toIntOrNull() ?: 3
            val eosId = props.getProperty("eos_id")?.toIntOrNull() ?: 2
            val padId = props.getProperty("pad_id")?.toIntOrNull() ?: 1
            val bosId = props.getProperty("bos_id")?.toIntOrNull() ?: 0
            val decoderStartId = props.getProperty("decoder_start_id")?.toIntOrNull() ?: 2
            val replacement = props.getProperty("replacement") ?: "\u2581"
            val prependAlways = props.getProperty("prepend_scheme", "always") == "always"

            val idToToken = arrayOfNulls<String>(dictSize)
            val tokenToId = HashMap<String, Int>(dictSize * 2)
            vocabStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (line.isEmpty()) continue
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val id = line.substring(0, tab).toIntOrNull() ?: continue
                    if (id !in 0 until dictSize) continue
                    val token = line.substring(tab + 1)
                    idToToken[id] = token
                    tokenToId[token] = id
                }
            }

            val mergeRank = HashMap<Pair<String, String>, Int>(250_000)
            mergesStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                var rank = 0
                for (line in lines) {
                    if (line.isEmpty()) continue
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    mergeRank[line.substring(0, tab) to line.substring(tab + 1)] = rank++
                }
            }

            val added = HashMap<String, Int>(64)
            addedStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (line.isEmpty()) continue
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val token = line.substring(0, tab)
                    val id = line.substring(tab + 1).toIntOrNull() ?: continue
                    added[token] = id
                }
            }

            return BpeTokenizer(
                idToToken = idToToken,
                tokenToId = tokenToId,
                mergeRank = mergeRank,
                addedTokens = added,
                dictSize = dictSize,
                unkId = unkId,
                eosId = eosId,
                padId = padId,
                bosId = bosId,
                decoderStartId = decoderStartId,
                replacement = replacement,
                prependAlways = prependAlways,
            )
        }
    }
}
