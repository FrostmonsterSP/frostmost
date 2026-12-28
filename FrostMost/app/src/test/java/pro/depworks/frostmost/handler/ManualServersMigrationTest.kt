package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.util.JsonUtil

/** What the user added leaves the subscriptions for "Manual", and no server is lost on the way. */
class ManualServersMigrationTest : MmkvStorageTestCase() {
    private fun group(id: String, item: SubscriptionItem, vararg servers: ProfileItem) {
        // A fixed time, so that two runs can be compared.
        SubscriptionStore.encodeSubscription(id, item.copy(addedTime = 1))
        servers.forEach { it.subscriptionId = id }
        mainValues["SUB_SERVERS_$id"] = JsonUtil.toJson(servers.map { it.remarks })
        servers.forEach { profileValues[it.remarks] = JsonUtil.toJson(it) }
    }

    private fun server(guid: String, addedTime: Long = 100, type: EConfigType = EConfigType.VLESS) =
        ProfileItem(configType = type, remarks = guid, addedTime = addedTime)

    private fun subscription(lastUpdated: Long = 1000) =
        SubscriptionItem(remarks = "Provider", url = "https://panel.example.invalid/sub", lastUpdated = lastUpdated)

    private fun manual(vararg servers: ProfileItem, item: SubscriptionItem = SubscriptionItem(remarks = "Default")) =
        group(DEFAULT_SUBSCRIPTION_ID, item, *servers)

    private fun migrate(): Boolean = mockStatic(Log::class.java).use { ManualServersMigration.moveUserServersToManual() }

    private fun manualServers() = MmkvManager.decodeServerList(DEFAULT_SUBSCRIPTION_ID)

    @Test
    fun aGroupWithoutALinkBecomesManual() {
        manual(server("own"))
        group("friends", SubscriptionItem(remarks = "Friends"), server("a"), server("b"))
        mainValues["SELECTED_SERVER"] = "b"
        settingsValues[AppConfig.CACHE_SUBSCRIPTION_ID] = "friends"

        assertTrue(migrate())

        assertEquals(listOf(DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
        assertEquals(listOf("own", "a", "b"), manualServers())
        assertTrue(isManualGroup(MmkvManager.decodeServerConfig("a")?.subscriptionId))
        assertNull(SubscriptionStore.decodeSubscription("friends"))
        assertFalse("SUB_SERVERS_friends" in mainValues)
        assertEquals("b", MmkvManager.getSelectServer())
        assertEquals(DEFAULT_SUBSCRIPTION_ID, settingsValues[AppConfig.CACHE_SUBSCRIPTION_ID])
    }

    @Test
    fun onlyTheServersOfTheUserLeaveASubscription() {
        manual()
        group(
            "provider", subscription(lastUpdated = 1000),
            server("theirs", addedTime = 1000),
            server("added", addedTime = 1001),
            server("fastest", addedTime = 1, type = EConfigType.POLICYGROUP),
            server("chain", addedTime = 1, type = EConfigType.PROXYCHAIN),
        )

        assertTrue(migrate())

        assertEquals(listOf("theirs"), MmkvManager.decodeServerList("provider"))
        assertEquals("provider", MmkvManager.decodeServerConfig("theirs")?.subscriptionId)
        assertEquals(listOf("added", "fastest", "chain"), manualServers())
        assertEquals(listOf("provider", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }

    @Test
    fun aSubscriptionThatWasNeverUpdatedKeepsItsServers() {
        manual()
        group("provider", subscription(lastUpdated = -1), server("a", addedTime = 5000))

        assertTrue(migrate())

        assertEquals(listOf("a"), MmkvManager.decodeServerList("provider"))
        assertTrue(manualServers().isEmpty())
    }

    @Test
    fun aGroupOfServersFollowsItsMembers() {
        manual(server("fastest", type = EConfigType.POLICYGROUP).copy(policyGroupSubscriptionId = "friends"))
        group("friends", SubscriptionItem(remarks = "Friends"), server("a"))

        assertTrue(migrate())

        assertEquals(DEFAULT_SUBSCRIPTION_ID, MmkvManager.decodeServerConfig("fastest")?.policyGroupSubscriptionId)
    }

    @Test
    fun theOnlyGroupBringsItsChainIntoAnEmptyManual() {
        manual()
        group("friends", SubscriptionItem(remarks = "Friends", prevProfile = "entry", nextProfile = "exit"), server("a"))

        assertTrue(migrate())

        val item = checkNotNull(SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID))
        assertEquals("entry" to "exit", item.prevProfile to item.nextProfile)
        assertEquals(DEFAULT_SUBSCRIPTION_ID, MmkvManager.decodeServerConfig("a")?.subscriptionId)
    }

    @Test
    fun aMovedServerDoesNotGetTheChainOfManual() {
        manual(server("own"), item = SubscriptionItem(remarks = "Default", prevProfile = "entry"))
        group("friends", SubscriptionItem(remarks = "Friends", nextProfile = "exit"), server("a"))

        assertTrue(migrate())

        assertEquals("entry", SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID)?.prevProfile)
        assertNull(SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID)?.nextProfile)
        // A server without a group goes out without a chain, as it did before.
        assertEquals("", MmkvManager.decodeServerConfig("a")?.subscriptionId)
    }

    @Test
    fun aManualGroupWithALinkBecomesASubscription() {
        manual(server("theirs", addedTime = 10), server("added", addedTime = 2000), item = subscription(lastUpdated = 1000))

        assertTrue(migrate())

        val (own, manual) = SubscriptionStore.decodeSubscriptions()
        assertEquals("https://panel.example.invalid/sub", own.subscription.url)
        assertEquals(listOf("theirs"), MmkvManager.decodeServerList(own.guid))
        assertEquals(own.guid, MmkvManager.decodeServerConfig("theirs")?.subscriptionId)
        assertEquals(DEFAULT_SUBSCRIPTION_ID, manual.guid)
        assertEquals("", manual.subscription.url)
        assertEquals(listOf("added"), manualServers())
    }

    @Test
    fun manualIsCreatedTurnedOnAndLast() {
        group("provider", subscription(), server("a"))
        assertTrue(migrate())
        assertEquals(listOf("provider", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())

        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Mine", enabled = false))
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf(DEFAULT_SUBSCRIPTION_ID, "provider"))
        assertTrue(migrate())

        assertEquals(listOf("provider", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
        assertEquals("Mine" to true, SubscriptionStore.decodeSubscription(DEFAULT_SUBSCRIPTION_ID)?.let { it.remarks to it.enabled })
    }

    /** The process may die between any two writes; every server stays listed, and the next start finishes the work. */
    @Test
    fun anInterruptedMoveIsFinishedByTheNextOne() {
        fun prepare() {
            listOf(mainValues, subValues, profileValues, settingsValues).forEach { it.clear() }
            manual(server("own"))
            group("friends", SubscriptionItem(remarks = "Friends"), server("a"), server("b"))
            group("provider", subscription(), server("theirs", addedTime = 1), server("added", addedTime = 5000))
            group("linked", subscription(), server("c", addedTime = 1))
        }
        val everyone = setOf("own", "a", "b", "theirs", "added", "c")
        prepare()
        migrate()
        val expected = listOf(mainValues, subValues, profileValues).map { it.toMap() }

        var interruptedAt = 0
        do {
            prepare()
            var left = interruptedAt++
            var failed = false
            listOf(main to mainValues, subs to subValues, profiles to profileValues).forEach { (storage, values) ->
                whenever(storage.encode(any<String>(), any<String>())).thenAnswer {
                    if (failed || left-- <= 0) false.also { failed = true }
                    else true.also { _ -> values[it.getArgument(0)] = it.getArgument(1) }
                }
            }
            val finished = migrate()
            assertEquals(!failed, finished)
            assertEquals(everyone, MmkvManager.decodeAllServerList().toSet(), "stopped after ${interruptedAt - 1} writes")

            listOf(main to mainValues, subs to subValues, profiles to profileValues).forEach { (storage, values) ->
                whenever(storage.encode(any<String>(), any<String>())).thenAnswer {
                    values[it.getArgument(0)] = it.getArgument(1)
                    true
                }
            }
            assertTrue(migrate())
            assertEquals(expected, listOf(mainValues, subValues, profileValues), "stopped after ${interruptedAt - 1} writes")
        } while (failed)
        assertTrue(interruptedAt > 5)
    }

    /** Release 1.1.1 kept a group of servers and a chain in "Manual" already, so its reference data stays as it is. */
    @Test
    fun theStoredDataOf111Keeps() {
        listOf(
            "MAIN" to mainValues, "SUB" to subValues, "PROFILE_FULL_CONFIG" to profileValues,
            "SERVER_RAW" to rawValues, "SERVER_AFF" to affiliationValues,
        ).forEach { (id, values) -> StoredData.copyTo(id, values) }
        val servers = MmkvManager.decodeAllServerList()
        val selected = MmkvManager.getSelectServer()

        assertTrue(migrate())

        assertEquals(servers, MmkvManager.decodeAllServerList())
        assertEquals(selected, MmkvManager.getSelectServer())
        servers.forEach { guid ->
            val group = StoredData.store("PROFILE_FULL_CONFIG").getValue(guid).asJsonObject["subscriptionId"].asString
            assertEquals(group, MmkvManager.decodeServerConfig(guid)?.subscriptionId)
        }
        assertEquals(StoredData.store("SERVER_RAW").keys, rawValues.keys)
        assertEquals(StoredData.store("SERVER_AFF").keys, affiliationValues.keys)
    }
}
