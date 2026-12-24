package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID

/**
 * Stored name of the internal default group. It stays the same in every language and in every backup;
 * the screens show a localized name in its place, see [subscriptionDisplayName].
 */
internal const val DEFAULT_SUBSCRIPTION_REMARKS = "Default"

/** Name to show for a group: [defaultName] for the default group unless the user gave it a name. */
internal fun subscriptionDisplayName(guid: String, remarks: String, defaultName: String): String =
    if (guid == DEFAULT_SUBSCRIPTION_ID && remarks == DEFAULT_SUBSCRIPTION_REMARKS) defaultName else remarks

/**
 * Name to store after editing, the reverse of [subscriptionDisplayName]: an untouched localized name
 * of the default group must not turn into a name the user chose, or it would stop following the language.
 */
internal fun subscriptionStoredName(guid: String, edited: String, defaultName: String): String =
    if (guid == DEFAULT_SUBSCRIPTION_ID && edited == defaultName) DEFAULT_SUBSCRIPTION_REMARKS else edited
