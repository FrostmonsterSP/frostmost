package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Where the internal default group sits in the stored group index.
 *
 * The default group is the fallback for servers without a subscription, so on a fresh install it is
 * created before the person adds anything. It must therefore never be the first card: that is the one
 * the home screen opens on, and it used to be an empty "Default".
 *
 * Storage comes from [MmkvStorageTestCase]: the handles are static, so the suite shares one stubbing of
 * them instead of re-mocking in a way that would cancel a neighbouring suite.
 */
class DefaultSubscriptionOrderTest : MmkvStorageTestCase() {

    /**
     * The case that actually broke: the default group exists first, the subscription is imported
     * afterwards, and the import appends. Every group created after the default one must land ahead of
     * it, otherwise the home screen opens on the empty default card.
     */
    @Test
    fun aGroupAddedAfterTheDefaultOneTakesTheFirstPosition() {
        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))

        SubscriptionStore.encodeSubscription("imported", SubscriptionItem(remarks = "Mine"))

        assertEquals(listOf("imported", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
        assertEquals(
            listOf("Mine"),
            SubscriptionStore.decodeSubscriptions()
                .filter { it.guid != DEFAULT_SUBSCRIPTION_ID }
                .map { it.subscription.remarks },
        )
    }

    @Test
    fun laterGroupsKeepTheirArrivalOrderAheadOfTheDefaultGroup() {
        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))
        SubscriptionStore.encodeSubscription("first", SubscriptionItem(remarks = "First"))
        SubscriptionStore.encodeSubscription("second", SubscriptionItem(remarks = "Second"))

        assertEquals(listOf("first", "second", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun creatingTheDefaultGroupFirstStillLeavesItAlone() {
        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))

        assertEquals(listOf(DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun reSavingAnExistingGroupDoesNotMoveAnything() {
        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))
        SubscriptionStore.encodeSubscription("a", SubscriptionItem(remarks = "A"))
        SubscriptionStore.encodeSubscription("b", SubscriptionItem(remarks = "B"))
        val before = mainValues["SUB_IDS"]

        // Selecting a server in a group rewrites that group's item; the index must not move.
        SubscriptionStore.encodeSubscription("b", SubscriptionItem(remarks = "B renamed"))

        assertEquals(before, mainValues["SUB_IDS"])
        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun aListWithoutTheDefaultGroupIsLeftInArrivalOrder() {
        SubscriptionStore.encodeSubscription("a", SubscriptionItem(remarks = "A"))
        SubscriptionStore.encodeSubscription("b", SubscriptionItem(remarks = "B"))

        assertEquals(listOf("a", "b"), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun repairPullsAnAlreadyLeadingDefaultGroupToTheEnd() {
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf(DEFAULT_SUBSCRIPTION_ID, "a", "b"))

        moveDefaultSubscriptionToEnd()

        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun repairOnlyTouchesTheDefaultGroupAndKeepsTheRestInPlace() {
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf("a", DEFAULT_SUBSCRIPTION_ID, "b"))

        moveDefaultSubscriptionToEnd()

        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun repairLeavesAnAlreadyTrailingDefaultGroupUnwritten() {
        val stored = JsonUtil.toJson(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID))
        mainValues["SUB_IDS"] = stored

        moveDefaultSubscriptionToEnd()

        assertEquals(stored, mainValues["SUB_IDS"])
    }
}
