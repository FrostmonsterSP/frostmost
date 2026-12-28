package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil

/**
 * The lists of servers and subscriptions are changed by several processes. The other process is played here: it adds an entry
 * right after this one has read the list, or, when this one holds the lock, as soon as the lock is free.
 */
class StorageIndexLockTest : MmkvStorageTestCase() {
    private var holds = 0
    private var pending: (() -> Unit)? = null

    @BeforeEach
    fun playTheLock() {
        holds = 0
        pending = null
        whenever(main.lock()).thenAnswer { holds++ }
        whenever(main.unlock()).thenAnswer {
            holds--
            if (holds == 0) runOther()
            null
        }
    }

    private fun runOther() {
        val write = pending ?: return
        pending = null
        write()
    }

    /** Lets the other process add [entry] to the list under [key] at the worst moment. */
    private fun otherProcessAdds(key: String, entry: String) {
        var asked = false
        whenever(main.decodeString(any())).thenAnswer { call ->
            val read = mainValues[call.getArgument<String>(0)]
            if (!asked && call.getArgument<String>(0) == key) {
                asked = true
                pending = { mainValues[key] = JsonUtil.toJson(ids(key) + entry) }
                if (holds == 0) runOther()
            }
            read
        }
    }

    private fun ids(key: String): List<String> =
        mainValues[key]?.let { JsonUtil.fromJsonSafe(it, Array<String>::class.java) }?.toList().orEmpty()

    private fun storeServers(vararg guids: String) {
        mainValues[SERVERS] = JsonUtil.toJson(guids.toList())
        guids.forEach { profileValues[it] = """{"configType":"CUSTOM","subscriptionId":"group"}""" }
    }

    @Test
    fun deletingAServerKeepsOneAddedMeanwhile() {
        storeServers("a", "b")
        otherProcessAdds(SERVERS, "added")

        MmkvManager.removeServer("a")

        assertEquals(listOf("b", "added"), ids(SERVERS))
    }

    @Test
    fun deletingSeveralServersKeepsOneAddedMeanwhile() {
        storeServers("a", "b", "c")
        otherProcessAdds(SERVERS, "added")

        MmkvManager.removeServers(listOf("a", "b"), "group")

        assertEquals(listOf("c", "added"), ids(SERVERS))
    }

    /** A server that came after the group was emptied is listed: one that is stored and not listed is lost to the user. */
    @Test
    fun emptyingAGroupKeepsAServerAddedMeanwhile() {
        storeServers("a", "b")
        otherProcessAdds(SERVERS, "added")

        MmkvManager.removeServerViaSubid("group")

        assertEquals(listOf("added"), ids(SERVERS))
    }

    @Test
    fun aNewSubscriptionKeepsOneAddedMeanwhile() {
        mainValues[SUBSCRIPTIONS] = """["a"]"""
        otherProcessAdds(SUBSCRIPTIONS, "added")

        SubscriptionStore.encodeSubscription("b", SubscriptionItem(remarks = "B"))

        assertEquals(setOf("a", "b", "added"), ids(SUBSCRIPTIONS).toSet())
    }

    @Test
    fun deletingASubscriptionKeepsOneAddedMeanwhile() {
        mainValues[SUBSCRIPTIONS] = """["a","b"]"""
        otherProcessAdds(SUBSCRIPTIONS, "added")

        SubscriptionStore.removeSubscription("a")

        assertEquals(setOf("b", "added"), ids(SUBSCRIPTIONS).toSet())
    }

    @Test
    fun theLockIsAlwaysReleased() {
        storeServers("a", "b")
        MmkvManager.removeServer("a")
        MmkvManager.removeServer("missing")
        MmkvManager.removeServers(listOf("b"), "group")
        SubscriptionStore.encodeSubscription("s", SubscriptionItem())
        SubscriptionStore.removeSubscription("s")

        assertEquals(0, holds)
    }

    private companion object {
        const val SERVERS = "SUB_SERVERS_group"
        const val SUBSCRIPTIONS = "SUB_IDS"
    }
}
