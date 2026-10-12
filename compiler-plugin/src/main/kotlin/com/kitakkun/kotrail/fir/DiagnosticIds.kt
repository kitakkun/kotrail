package com.kitakkun.kotrail.fir

/**
 * The ids a `@Suppress` names Kotrail diagnostics by: the name of each diagnostic's factory at
 * either severity (its base name, and the base name with the `_WARNING` / `_ERROR` suffix, see
 * [TunableDiagnostic0]), and the old ids of [KotrailDiagnostics.RENAMED].
 */
internal object DiagnosticIds {
    private val SEVERITY_SUFFIXES = listOf("_WARNING", "_ERROR")

    /** Every id that names a current diagnostic, with and without a severity suffix. */
    val current: Set<String> by lazy { KotrailDiagnosticRenderers.MAP.factories.mapTo(HashSet()) { it.name } }

    /**
     * The current id that the old [id] became, or `null` when [id] was not renamed. A severity
     * suffix carries over when the new diagnostic has a factory of that name, and is dropped
     * otherwise, leaving the base name, which suppresses at either severity. An id renamed more
     * than once is followed to its newest name.
     */
    fun renamedTo(id: String): String? {
        val renamed = KotrailDiagnostics.RENAMED
        val suffix = SEVERITY_SUFFIXES.firstOrNull { id.endsWith(it) && id.removeSuffix(it) in renamed }.orEmpty()
        val first = renamed[id.removeSuffix(suffix)] ?: return null
        val newest = generateSequence(first) { renamed[it] }.take(renamed.size).last()
        return (newest + suffix).takeIf { it in current } ?: newest
    }

    /**
     * The current ids close enough to [id] to be a misspelling of it, the nearest first: at most
     * a fifth as many edits as the id has characters after the prefix, and at least one and at
     * most three.
     */
    fun closeTo(id: String): List<String> {
        val written = id.removePrefix(KotrailDiagnostics.PREFIX)
        val limit = (written.length / 5).coerceIn(1, 3)
        return current.map { it to editDistance(written, it.removePrefix(KotrailDiagnostics.PREFIX)) }
            .filter { (_, distance) -> distance <= limit }
            .sortedWith(compareBy({ (_, distance) -> distance }, { (candidate, _) -> candidate }))
            .map { (candidate, _) -> candidate }
    }

    /** The Levenshtein distance: how many characters to insert, delete or replace to turn [a] into [b]. */
    private fun editDistance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val row = IntArray(b.length + 1)
            row[0] = i + 1
            for (j in b.indices) {
                val replace = previous[j] + if (a[i] == b[j]) 0 else 1
                row[j + 1] = minOf(replace, previous[j + 1] + 1, row[j] + 1)
            }
            previous = row
        }
        return previous[b.length]
    }
}
