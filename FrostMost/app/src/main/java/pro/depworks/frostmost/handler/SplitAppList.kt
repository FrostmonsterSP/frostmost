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

    /** Writes [packages] in the format [parse] and [read] accept: one name per line. */
    fun write(packages: Set<String>): String = packages.sorted().joinToString("\n")

    /**
     * Reads a list from the clipboard. Exports of version 1.0.1 and older start with a line `true` or
     * `false`, their bypass mode; that line is dropped, as pasting a list never changes the mode.
     */
    fun readClipboard(content: String): SplitAppListEntries? {
        val lines = content.lines().dropWhile(String::isBlank)
        val hasModeLine = lines.firstOrNull()?.trim() in setOf("true", "false")
        return read((if (hasModeLine) lines.drop(1) else lines).joinToString("\n"))
    }

    /**
     * Downloads [url] with [fetch] and reads it, so a slow host becomes a failure rather than a
     * wait. [fetch] is a parameter because the transport is a singleton a unit test cannot stub.
     */
    fun load(url: String, fetch: (String) -> String?): SplitAppListEntries? = fetch(url)?.let(::read)
}
