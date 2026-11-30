package io.github.dsyphr.translation

/**
 * Kotlin port of the parts of AI4Bharat's `IndicProcessor` that the app needs
 * for its 21 Indic languages plus English.
 *
 * IndicTrans2 uses a Devanagari-unified tokenizer. Devanagari-script languages
 * pass through, Bengali-script and other Brahmic scripts are transliterated to
 * Devanagari before encoding and back after decoding, and Urdu is handled in
 * its native Arabic script.
 */
class IndicPreprocessor {

    data class Preprocessed(val body: String, val placeholders: Map<String, String>)

    fun preprocess(text: String, srcLang: String, tgtLang: String): Preprocessed {
        val srcIso = isoOf(srcLang)
        var s = puncNorm(text)
        val (normalized, placeholders) = normalizeDigitsAndPlaceholders(s)
        s = normalized

        val body = if (srcIso == "en") {
            englishTokenize(commonNormalize(s))
        } else {
            // Most Indic scripts are transliterated to the Devanagari-unified
            // tokenizer space. Arabic-script Urdu is left in its native script
            // because the model handles it directly.
            val normalizer = when (srcIso) {
                "bn", "as", "mni" -> ::normalizeBengali

                "hi", "brx", "doi", "gom", "mai", "ne", "sa", "ks", "sd" ->
                    ::normalizeDevanagari

                else -> ::commonNormalize
            }
            doIndicTokenizeAndTransliterate(
                sentence = s,
                normalizer = normalizer,
                iso = srcIso,
                transliterate = true,
            )
        }
        return Preprocessed(body.trim(), placeholders)
    }

    fun postprocess(text: String, lang: String, placeholders: Map<String, String>): String {
        var s = restorePlaceholders(text, placeholders)
        val iso = isoOf(lang)
        val out = if (iso == "en") {
            englishDetokenize(s)
        } else {
            s = transliterate(s, "hi", iso)
            indicDetokenize(s)
        }
        return guardRepetition(out)
    }

    /** Collapse a decoder degeneration such as "Ooooo…" or a repeated token. */
    private fun guardRepetition(text: String): String {
        var s = Regex("(.)\\1{12,}").replace(text) { it.groupValues[1].repeat(2) }
        s = Regex("\\b(\\S+)( \\1){5,}\\b").replace(s) { it.groupValues[1] }
        return s
    }

    // ---------------------------------------------------------------- language

    private fun isoOf(flores: String): String = TranslationLanguage.fromFlores(flores)?.iso ?: "hi"

    // ------------------------------------------------------------ punctuation

    private val puncReplacements: List<Pair<Regex, String>> = listOf(
        Regex("\\r") to "",
        Regex("\\(\\s*") to "(",
        Regex("\\s*\\)") to ")",
        Regex("\\s:\\s?") to ":",
        Regex("\\s;\\s?") to ";",
        Regex("[`\u00B4\u2018\u201A\u2019]") to "'",
        Regex("[\u201E\u201C\u201D\u00AB\u00BB]") to "\"",
        Regex("[\u2013\u2014]") to "-",
        Regex("\\.\\.\\.") to "...",
        Regex(" %") to "%",
        Regex("n\u00BA ") to "n\u00BA ",
        Regex(" \u00BAC") to " \u00BAC",
        Regex(", ") to ", ",
    )

    private val multiSpace = Regex("[ ]{2,}")
    private val endBracketSpacePunc = Regex("\\) ([.!:?;,])")
    private val digitSpacePercent = Regex("(\\d) %")
    private val doubleQuotePunc = Regex("\"([,.:]+)")
    private val digitNbspDigit = Regex("(\\d)\u00A0(\\d)")

    private fun puncNorm(input: String): String {
        var s = input
        for ((pattern, replacement) in puncReplacements) {
            s = pattern.replace(s, replacement)
        }
        s = Regex(" [?!;]").replace(s) { it.value.trim() }
        s = multiSpace.replace(s, " ")
        s = endBracketSpacePunc.replace(s) { ")" + it.groupValues[1] }
        s = digitSpacePercent.replace(s) { it.groupValues[1] + "%" }
        s = doubleQuotePunc.replace(s) { it.groupValues[1] + "\"" }
        s = digitNbspDigit.replace(s) { it.groupValues[1] + "." + it.groupValues[2] }
        return s.trim()
    }

    // --------------------------------------------------------------- normalize

    private fun commonNormalize(text: String): String {
        var s = text
        s = s.replace("\uFEFF", "").replace("\uFFFE", "")
            .replace("\u2060", "").replace("\u00AD", "")
        s = s.replace("\u200B", " ").replace("\u00A0", " ")
        s = s.replace("\u200C", "").replace("\u200D", "")
        s = s.replace('\u201E', '"').replace('\u201C', '"').replace('\u201D', '"')
        s = s.replace('\u2013', '-').replace("\u2014", " - ")
        s = s.replace('\u00B4', '\'').replace('\u2018', '\'')
            .replace('\u201A', '\'').replace('\u2019', '\'')
        s = s.replace("''", "\"").replace("\u00B4\u00B4", "\"")
        s = s.replace("\u2026", "...")
        return s
    }

    private fun normalizeDevanagari(text: String): String {
        var s = commonNormalize(text)
        s = s.replace('\u0972', '\u090F')
        val nukta = "\u093C"
        s = s.replace("\u0929", "\u0928$nukta")
            .replace("\u0931", "\u0930$nukta")
            .replace("\u0934", "\u0933$nukta")
            .replace("\u0958", "\u0915$nukta")
            .replace("\u0959", "\u0916$nukta")
            .replace("\u095A", "\u0917$nukta")
            .replace("\u095B", "\u091C$nukta")
            .replace("\u095C", "\u0921$nukta")
            .replace("\u095D", "\u0922$nukta")
            .replace("\u095E", "\u092B$nukta")
            .replace("\u095F", "\u092F$nukta")
        s = s.replace('|', '\u0964')
        s = Regex("([\\u0900-\\u097F]):").replace(s) { it.groupValues[1] + "\u0903" }
        return s
    }

    private fun normalizeBengali(text: String): String {
        var s = commonNormalize(text)
        val nukta = "\u09BC"
        s = s.replace("\u09DC", "\u09A1$nukta")
            .replace("\u09DD", "\u09A2$nukta")
            .replace("\u09DF", "\u09AF$nukta")
        s = s.replace('\u09E4', '\u0964').replace('\u09E5', '\u0965')
        s = s.replace('|', '\u0964').replace('\u09F7', '\u0964')
        s = s.replace("\u09C7\u09BE", "\u09CB")
            .replace("\u09C7\u09D7", "\u09CC")
        s = Regex("([\\u0980-\\u09FF]):").replace(s) { it.groupValues[1] + "\u0983" }
        return s
    }

    private val devanagariDigits = "0123456789"
    private val bengaliDigits = "০১২৩৪৫৬৭৮৯"
    private val arabicIndicDigits = "٠١٢٣٤٥٦٧٨٩"
    private val persianDigits = "۰۱۲۳۴۵۶۷۸۹"

    private fun normalizeDigitsAndPlaceholders(input: String): Pair<String, Map<String, String>> {
        val sb = StringBuilder(input.length)
        for (c in input) {
            val digit = when (c) {
                in '\u0966'..'\u096F' -> devanagariDigits[c - '\u0966']
                in '\u09E6'..'\u09EF' -> bengaliDigits[c - '\u09E6']
                in '\u0660'..'\u0669' -> arabicIndicDigits[c - '\u0660']
                in '\u06F0'..'\u06F9' -> persianDigits[c - '\u06F0']
                else -> c
            }
            sb.append(digit)
        }
        return wrapWithPlaceholders(sb.toString())
    }

    // ------------------------------------------------------------- placeholders

    private val emailPattern = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    // Catches a URL glued to the preceding word, which the general pattern
    // deliberately rejects with its lookbehind.
    private val bareUrlPattern = Regex("(?i)https?://\\S+")
    private val urlPattern = Regex(
        "\\b(?<![\\w/.])(?:(?:https?|ftp)://)?(?:(?:[\\w-]+\\.)+(?!\\.))(?:[\\w/\\-?#&=%.]+)+(?!\\.\\w+)\\b",
    )
    private val numeralPattern = Regex(
        "(~?\\d+\\.?\\d*\\s?%?\\s?-?\\s?~?\\d+\\.?\\d*\\s?%|~?\\d+%|\\d+[-/.,:']\\d+[-/.,:'+]\\d+(?:\\.\\d+)?|\\d+[-/.:'+]\\d+(?:\\.\\d+)?)",
    )
    private val emojiPattern = Regex(
        "[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}" +
            "\\x{FE00}-\\x{FE0F}\\x{200D}]+",
    )
    private val otherPattern = Regex("[A-Za-z0-9]*[#|@]\\w+")

    private fun wrapWithPlaceholders(text: String): Pair<String, Map<String, String>> {
        var s = text
        var serial = 1
        val map = LinkedHashMap<String, String>()
        val patterns = listOf(
            emailPattern,
            bareUrlPattern,
            urlPattern,
            emojiPattern,
            numeralPattern,
            otherPattern,
        )
        for (pattern in patterns) {
            val matches = pattern.findAll(s).map { it.value }.toSet()
            for (match in matches) {
                if (pattern === urlPattern && match.replace(".", "").length < 4) continue
                if (pattern === numeralPattern &&
                    match.replace(" ", "").replace(".", "").replace(":", "").length < 4
                ) {
                    continue
                }

                val placeholder = "<ID$serial>"
                for (variant in placeholderVariants(serial)) map[variant] = match
                s = s.replace(match, placeholder)
                serial++
            }
        }
        s = Regex("\\s+").replace(s, " ").replace(">/", ">").replace("]/", "]")
        return s to map
    }

    private fun placeholderVariants(serial: Int): List<String> = listOf(
        "<ID$serial>", "< ID$serial >", "[ID$serial]", "[ ID$serial ]", "[ID $serial]",
        "<ID$serial]", "< ID$serial]", "<ID$serial ]",
        "<id$serial>", "< id$serial >", "[id$serial]", "[ id$serial ]", "[id $serial]",
        "<id$serial]", "< id$serial]", "<id$serial ]",
    )

    private fun restorePlaceholders(text: String, map: Map<String, String>): String {
        var s = text
        for ((placeholder, value) in map.entries.sortedByDescending { it.key.length }) {
            s = s.replace(placeholder, value)
        }
        // A second translation hop (Indic→English→Indic) can transliterate
        // "<ID1>" into the target script. Match any bracketed marker carrying
        // the serial number and restore it.
        val serials = map.keys.mapNotNull { Regex("\\d+").find(it)?.value }.toSet()
        for (serial in serials) {
            val value = map.entries.firstOrNull {
                Regex("\\d+").find(it.key)?.value == serial
            }?.value ?: continue
            s = Regex("[<\\[]\\s*[^<>\\[\\]]{0,24}?" + serial + "\\s*[>\\]]")
                .replace(s, value)
        }
        // A decoder can drop an inline placeholder entirely. Losing a URL,
        // email, handle or hashtag changes the message, so put it back.
        val missing = map.values.distinct().filter { it.isNotBlank() && !s.contains(it) }
        if (missing.isNotEmpty()) {
            s = s.trimEnd() + " " + missing.joinToString(" ")
        }
        // Detokenisers can leave a space after a handle or hashtag marker.
        return Regex("([@#])\\s+").replace(s, "$1")
    }

    // ------------------------------------------------------- indic tokenization

    private val indicPunctChars: String = buildString {
        append("!\"#\$%&'()*+,-./:;<=>?@[\\]^_`{|}~")
        append("\u0964\u0965")
    }

    private val indicPunctRegex = Regex("[${escapeForClass(indicPunctChars)}]")

    private fun trivialTokenizeIndic(text: String): List<String> {
        val s = indicPunctRegex.replace(text.replace('\t', ' ')) { " ${it.value} " }
        return Regex("[ ]{2,}").replace(s, " ").trim()
            .split(' ')
            .filter { it.isNotEmpty() }
    }

    private fun doIndicTokenizeAndTransliterate(
        sentence: String,
        normalizer: (String) -> String,
        iso: String,
        transliterate: Boolean,
    ): String {
        val normalized = normalizer(sentence.trim())
        val tokens = trivialTokenizeIndic(normalized)
        var joined = tokens.joinToString(" ")
        if (transliterate) {
            joined = transliterate(joined, iso, "hi")
            joined = joined.replace(" \u094D ", "\u094D")
        }
        return joined
    }

    /**
     * Brahmic scripts share the same Unicode block layout closely enough that
     * a block-offset mapping to/from Devanagari is both fast and surprisingly
     * accurate. This is the same trick the Bengali support used, generalised to
     * the scripts IndicTrans2 needs (it expects Devanagari-unified input and
     * emits Devanagari that must be transliterated back for the target).
     */
    private val scriptBases = mapOf(
        "hi" to 0x0900,
        "bn" to 0x0980,
        "as" to 0x0980,
        "mni" to 0x0980,
        "pa" to 0x0A00,
        "gu" to 0x0A80,
        "or" to 0x0B00,
        "ta" to 0x0B80,
        "te" to 0x0C00,
        "kn" to 0x0C80,
        "ml" to 0x0D00,
    )

    fun transliterate(text: String, from: String, to: String): String {
        val fromBase = scriptBases[from] ?: return text
        val toBase = scriptBases[to] ?: return text
        if (fromBase == toBase) return text
        val sb = StringBuilder(text.length)
        for (c in text) {
            val offset = c.code - fromBase
            if (offset in 0..0x6F && c != '\u0964' && c != '\u0965') {
                sb.append((toBase + offset).toChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ english

    private val englishPunct = Regex("([.,!?;:()\\[\\]{}\"<>])")
    private val englishContraction = Regex("(?i)(n't|'s|'re|'ve|'ll|'d|'m)\\b")
    private val spaces = Regex("\\s+")

    private fun englishTokenize(text: String): String {
        var s = commonNormalize(text)
        s = spaces.replace(s, " ").trim()
        s = englishPunct.replace(s) { " ${it.groupValues[1]} " }
        s = englishContraction.replace(s) { " ${it.groupValues[1]}" }
        s = s.replace("'", " ' ")
        return spaces.replace(s, " ").trim()
    }

    private val contractionSpace = Regex(
        "(?i)\\b(I|you|we|they|he|she|it|that|there|what|who)\\s+'\\s*(m|s|re|ve|ll|d)\\b",
    )
    private val clockSpace = Regex("(\\d)\\s*:\\s*(\\d)")

    private fun englishDetokenize(text: String): String {
        var s = spaces.replace(text, " ").trim()
        s = Regex("\\s+([,.;:!?%)\\]}])").replace(s) { it.groupValues[1] }
        s = Regex("([(\\[{<])\\s+").replace(s) { it.groupValues[1] }
        s = contractionSpace.replace(s) { it.groupValues[1] + "'" + it.groupValues[2] }
        s = clockSpace.replace(s) { it.groupValues[1] + ":" + it.groupValues[2] }
        return spaces.replace(s, " ").trim()
    }

    // ----------------------------------------------------------------- indic detok

    private val leftAttach = "!%)]},.:;>?\u0964\u0965"
    private val rightAttach = "#\$([{<@"
    private val lrAttach = "-/\\"
    private fun escapeForClass(chars: String): String = buildString {
        for (c in chars) {
            if (c in "\\^]-[") append('\\')
            append(c)
        }
    }
    private val leftAttachRegex = Regex("[ ]([${escapeForClass(leftAttach)}])")
    private val rightAttachRegex = Regex("([${escapeForClass(rightAttach)}])[ ]")
    private val lrAttachRegex = Regex("[ ]([${escapeForClass(lrAttach)}])[ ]")

    private fun indicDetokenize(text: String): String {
        var s = text
        s = lrAttachRegex.replace(s) { it.groupValues[1] }
        s = leftAttachRegex.replace(s) { it.groupValues[1] }
        s = rightAttachRegex.replace(s) { it.groupValues[1] }

        for (punc in listOf('\'', '"', '`')) {
            var count = 0
            val out = StringBuilder(s.length)
            for (c in s) {
                if (c == punc) {
                    out.append(if (count % 2 == 0) "@RA" else "@LA")
                    count++
                } else {
                    out.append(c)
                }
            }
            s = out.toString()
                .replace("@RA ", punc.toString())
                .replace(" @LA", punc.toString())
                .replace("@RA", punc.toString())
                .replace("@LA", punc.toString())
        }
        return s
    }
}
