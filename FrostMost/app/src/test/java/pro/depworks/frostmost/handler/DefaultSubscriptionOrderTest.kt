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
        MmkvManager.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))

        MmkvManager.encodeSubscription("imported", SubscriptionItem(remarks = "Mine"))

        assertEquals(listOf("imported", DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
        assertEquals(
            listOf("Mine"),
            MmkvManager.decodeSubscriptions()
                .filter { it.guid != DEFAULT_SUBSCRIPTION_ID }
                .map { it.subscription.remarks },
        )
    }

    @Test
    fun laterGroupsKeepTheirArrivalOrderAheadOfTheDefaultGroup() {
        MmkvManager.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))
        MmkvManager.encodeSubscription("first", SubscriptionItem(remarks = "First"))
        MmkvManager.encodeSubscription("second", SubscriptionItem(remarks = "Second"))

        assertEquals(listOf("first", "second", DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
    }

    @Test
    fun creatingTheDefaultGroupFirstStillLeavesItAlone() {
        MmkvManager.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))

        assertEquals(listOf(DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
    }

    @Test
    fun reSavingAnExistingGroupDoesNotMoveAnything() {
        MmkvManager.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default"))
        MmkvManager.encodeSubscription("a", SubscriptionItem(remarks = "A"))
        MmkvManager.encodeSubscription("b", SubscriptionItem(remarks = "B"))
        val before = mainValues["SUB_IDS"]

        // Selecting a server in a group rewrites that group's item; the index must not move.
        MmkvManager.encodeSubscription("b", SubscriptionItem(remarks = "B renamed"))

        assertEquals(before, mainValues["SUB_IDS"])
        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
    }

    @Test
    fun aListWithoutTheDefaultGroupIsLeftInArrivalOrder() {
        MmkvManager.encodeSubscription("a", SubscriptionItem(remarks = "A"))
        MmkvManager.encodeSubscription("b", SubscriptionItem(remarks = "B"))

        assertEquals(listOf("a", "b"), MmkvManager.decodeSubsList())
    }

    @Test
    fun repairPullsAnAlreadyLeadingDefaultGroupToTheEnd() {
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf(DEFAULT_SUBSCRIPTION_ID, "a", "b"))

        moveDefaultSubscriptionToEnd()

        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
    }

    @Test
    fun repairOnlyTouchesTheDefaultGroupAndKeepsTheRestInPlace() {
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf("a", DEFAULT_SUBSCRIPTION_ID, "b"))

        moveDefaultSubscriptionToEnd()

        assertEquals(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID), MmkvManager.decodeSubsList())
    }

    @Test
    fun repairLeavesAnAlreadyTrailingDefaultGroupUnwritten() {
        val stored = JsonUtil.toJson(listOf("a", "b", DEFAULT_SUBSCRIPTION_ID))
        mainValues["SUB_IDS"] = stored

        moveDefaultSubscriptionToEnd()

        assertEquals(stored, mainValues["SUB_IDS"])
    }
}
