package io.github.dsyphr.translation

/** Small thread-safe LRU cache for translated strings and their confidence. */
class TranslationCache(private val maxEntries: Int = 512) {
    private val map = object : LinkedHashMap<String, TranslationOutput>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TranslationOutput>?): Boolean =
            size > maxEntries
    }

    private fun key(src: String, tgt: String, text: String): String = "$src\u0000$tgt\u0000$text"

    @Synchronized
    fun get(src: String, tgt: String, text: String): TranslationOutput? = map[key(src, tgt, text)]

    @Synchronized
    fun put(src: String, tgt: String, text: String, output: TranslationOutput) {
        map[key(src, tgt, text)] = output
    }

    @Synchronized
    fun clear() = map.clear()
}
