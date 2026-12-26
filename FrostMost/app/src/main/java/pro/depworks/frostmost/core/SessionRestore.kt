package pro.depworks.frostmost.core

/**
 * Whether the connection comes back after a reboot or an update of the app: only when it was on before.
 *
 * @param enabled The setting; it is on until the user turns it off.
 * @param wasOn The recorded session, null when nothing was recorded yet.
 * @param appUpdated The event is an update of the app, not a reboot.
 * @param choseAutoStart The user turned the setting on. Versions that recorded no session connected by this
 * alone, so the update from one of them still follows it. Remove it together with updates from 1.0.1.
 */
internal fun shouldRestoreSession(
    enabled: Boolean,
    wasOn: Boolean?,
    appUpdated: Boolean,
    choseAutoStart: Boolean,
): Boolean = enabled && (wasOn ?: (appUpdated && choseAutoStart))
