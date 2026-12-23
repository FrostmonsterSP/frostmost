package pro.depworks.frostmost.handler

/** The package names a bypass list should be applied as, together with how many lines were skipped while reading it. */
data class SplitAppListEntries(val entries: List<String>, val skipped: Int)

/** Full Android package names from a remote bypass list. */
object SplitAppList {
    private val packageName = Regex("(?:[A-Za-z_][A-Za-z0-9_]*\\.)+[A-Za-z_][A-Za-z0-9_]*")

    fun parse(content: String): Set<String>? {
        val names = content.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (names.isEmpty() || names.any { !packageName.matches(it) }) return null
        return names.toSet()
    }

    /**
     * Reads a list to apply as it stands: a line that is not a package name is skipped instead of
     * failing the whole file, valid entries are deduplicated in the file's own order, and `null`
     * means there was nothing worth applying, so the caller keeps what it already has.
     */
    fun read(content: String): SplitAppListEntries? {
        val entries = linkedSetOf<String>()
        var skipped = 0
        content.lineSequence().forEach { line ->
            val name = line.trim()
            when {
                name.isEmpty() || name.startsWith("#") -> {}
                packageName.matches(name) -> entries.add(name)
                else -> skipped++
            }
        }
        return if (entries.isEmpty()) null else SplitAppListEntries(entries.toList(), skipped)
    }

    /** What the periodic task does with a downloaded list. */
    sealed interface PeriodicFetch {
        /** No response or an HTTP failure: worth another try. */
        data object Unavailable : PeriodicFetch

        /** A response that is not a valid list: keep the applied selection and wait for the next period. */
        data object Rejected : PeriodicFetch

        data class Valid(val packages: Set<String>) : PeriodicFetch
    }

    /**
     * Classifies a periodic download. Content does not get better by downloading it again, so
     * only a missing response is [PeriodicFetch.Unavailable]; retrying a rejected list would
     * fetch it again and again with WorkManager's backoff.
     */
    fun classifyPeriodic(content: String?): PeriodicFetch {
        if (content == null) return PeriodicFetch.Unavailable
        return parse(content)?.let(PeriodicFetch::Valid) ?: PeriodicFetch.Rejected
    }

    /**
     * Downloads [url] with [fetch] and reads it, so a slow host becomes a failure rather than a
     * wait. [fetch] is a parameter because the transport is a singleton a unit test cannot stub.
     */
    fun load(url: String, fetch: (String) -> String?): SplitAppListEntries? = fetch(url)?.let(::read)
}
