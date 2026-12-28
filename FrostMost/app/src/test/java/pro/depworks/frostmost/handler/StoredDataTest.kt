package pro.depworks.frostmost.handler

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.util.JsonUtil

/** What release 1.1.1 stored is read completely, in its order and under its identifiers. */
class StoredDataTest : MmkvStorageTestCase() {
    private val main = StoredData.store("MAIN")

    @BeforeEach
    fun installStoredData() {
        StoredData.copyTo("MAIN", mainValues)
        StoredData.copyTo("SUB", subValues)
        StoredData.copyTo("PROFILE_FULL_CONFIG", profileValues)
        StoredData.copyTo("SERVER_RAW", rawValues)
        StoredData.copyTo("SERVER_AFF", affiliationValues)
        StoredData.copyTo("SETTING", settingsValues)
    }

    private fun strings(value: JsonElement?) = checkNotNull(value).asJsonArray.map { it.asString }

    private fun json(value: Any?) = JsonParser.parseString(JsonUtil.toJson(value))

    @Test
    fun groupsServersAndTheSelectionKeepTheirOrder() {
        val groups = strings(main["SUB_IDS"])

        assertEquals(groups, SubscriptionStore.decodeSubscriptions().map { it.guid })
        assertEquals(AppConfig.DEFAULT_SUBSCRIPTION_ID, groups.last())
        groups.forEach { assertEquals(strings(main["SUB_SERVERS_$it"]), MmkvManager.decodeServerList(it)) }
        assertEquals(groups.flatMap { strings(main["SUB_SERVERS_$it"]) }, MmkvManager.decodeAllServerList())
        assertEquals(checkNotNull(main["SELECTED_SERVER"]).asString, MmkvManager.getSelectServer())
    }

    @Test
    fun everyFieldSurvivesReadingAndWriting() {
        StoredData.store("PROFILE_FULL_CONFIG").forEach { (guid, stored) ->
            assertEquals(stored, json(MmkvManager.decodeServerConfig(guid)), guid)
        }
        StoredData.store("SUB").forEach { (id, stored) ->
            assertEquals(stored, json(SubscriptionStore.decodeSubscription(id)), id)
        }
        StoredData.store("SERVER_AFF").forEach { (guid, stored) ->
            assertEquals(stored, json(MmkvManager.decodeServerAffiliationInfo(guid)), guid)
        }
        StoredData.store("SERVER_RAW").forEach { (guid, stored) ->
            assertEquals(stored.toString(), MmkvManager.decodeServerRaw(guid))
        }
        assertEquals(StoredData.store("SETTING")[AppConfig.PREF_ROUTING_RULESET], json(MmkvManager.decodeRoutingRulesets()))
    }

    @Test
    fun everyServerBelongsToOneGroup() {
        val listed = strings(main["SUB_IDS"]).flatMap { strings(main["SUB_SERVERS_$it"]) }

        assertEquals(listed.size, listed.toSet().size)
        assertEquals(StoredData.store("PROFILE_FULL_CONFIG").keys, listed.toSet())
    }
}
