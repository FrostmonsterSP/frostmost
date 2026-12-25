package pro.depworks.frostmost.core

/** The stored form of the core version: `<install time>|<version>`, valid for that installed APK only. */
internal object CoreVersionCache {
    private const val SEPARATOR = '|'

    fun write(version: String, installStamp: Long): String = "$installStamp$SEPARATOR$version"

    /** The stored version, or null when it is missing, malformed or belongs to another APK. */
    fun read(stored: String?, installStamp: Long?): String? {
        if (stored == null || installStamp == null) return null
        if (stored.substringBefore(SEPARATOR, "").toLongOrNull() != installStamp) return null
        return stored.substringAfter(SEPARATOR).ifBlank { null }
    }
}
