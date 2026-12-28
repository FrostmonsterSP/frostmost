package pro.depworks.frostmost.handler

/**
 * One setting of the app, described in one place: its key, its value while nothing is stored and what a change of it means.
 * The key is persisted: never rename one.
 */
sealed class AppSetting<T : Any>(
    val key: String,
    /** What a screen shows while nothing is stored. */
    val default: () -> T,
    /** Written by the first start where the key is empty, so that the user finds a value to edit. */
    val storedDefault: String?,
    /** The running core reads it, so the VPN must restart to apply a change. */
    val restartsCore: Boolean,
    /** "Reset settings" removes it. */
    val isResettable: Boolean,
) {
    abstract fun read(): T
    abstract fun write(value: T)
}

class SwitchSetting(
    key: String,
    storedDefault: String? = null,
    restartsCore: Boolean = true,
    isResettable: Boolean = true,
    default: () -> Boolean,
) : AppSetting<Boolean>(key, default, storedDefault, restartsCore, isResettable) {
    override fun read(): Boolean = default()
    override fun write(value: Boolean) = Unit
}

class TextSetting(
    key: String,
    storedDefault: String? = null,
    restartsCore: Boolean = true,
    isResettable: Boolean = true,
    default: () -> String,
) : AppSetting<String>(key, default, storedDefault, restartsCore, isResettable) {
    override fun read(): String = default()
    override fun write(value: String) = Unit
}

/** Every setting the user changes on a screen. */
object AppSettings {
    val all: List<AppSetting<*>> = emptyList()
}
