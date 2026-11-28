package io.github.dsyphr.translation

/** Small thread-safe LRU cache for translated strings. */
class TranslationCache(private val maxEntries: Int = 512) {
    private val map = object : LinkedHashMap<String, String>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > maxEntries
    }

    private fun key(src: String, tgt: String, text: String): String = "$src\u0000$tgt\u0000$text"

    @Synchronized
    fun get(src: String, tgt: String, text: String): String? = map[key(src, tgt, text)]

    @Synchronized
    fun put(src: String, tgt: String, text: String, translation: String) {
        map[key(src, tgt, text)] = translation
    }

    @Synchronized
    fun clear() = map.clear()
}
