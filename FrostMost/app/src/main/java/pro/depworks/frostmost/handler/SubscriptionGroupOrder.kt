package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID

/**
 * Ordering of the internal default group in the group list.
 *
 * The default group is the fallback that holds servers without a subscription. It is not a group the
 * person added, so it must never take the first position: the home screen opens on the first card, and
 * a fresh install therefore used to open on an empty "Default" while the imported subscription sat
 * behind it.
 *
 * The rule is applied where a group is **added** ([SubscriptionStore.encodeSubscription]), not where the
 * default one is created: on a fresh install the default group is created first and the remaining
 * groups arrive after it, so enforcing the order at creation alone never sees the case that breaks.
 */

/**
 * The group list with [defaultId] moved behind every other group, everything else left in place.
 *
 * Returns [subsList] unchanged when the default group is already last or absent. Pulled out of
 * [MmkvManager] so the rule is testable without MMKV.
 */
internal fun withDefaultSubscriptionLast(subsList: MutableList<String>, defaultId: String): MutableList<String> {
    if (subsList.lastOrNull() == defaultId) return subsList
    if (!subsList.contains(defaultId)) return subsList
    val ordered = subsList.filterTo(mutableListOf()) { it != defaultId }
    ordered.add(defaultId)
    return ordered
}

/**
 * The same rule against the stored index, written back only when it changes something.
 *
 * Used where the list is repaired rather than extended — the migration path and the empty-list-after-
 * removal path — so a person who reordered groups by hand keeps that order everywhere else.
 */
internal fun moveDefaultSubscriptionToEnd() {
    val subsList = SubscriptionStore.decodeSubsList()
    val ordered = withDefaultSubscriptionLast(subsList, DEFAULT_SUBSCRIPTION_ID)
    if (ordered != subsList) {
        SubscriptionStore.encodeSubsList(ordered)
    }
}
