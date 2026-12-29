package pro.depworks.frostmost.handler

import android.content.Context
import android.content.res.AssetManager
import android.text.TextUtils
import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.core.CoreConfigContextBuilder
import pro.depworks.frostmost.dto.entities.GroupApps
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.util.JsonUtil
import java.io.File
import java.io.FileNotFoundException

/** Each group has rules and apps of its own; what 1.1.1 had for all of them is where each one starts. */
class GroupSettingsTest : MmkvStorageTestCase() {
    private val context = mock<Context>()
    private var chosenApps: MutableSet<String>? = null

    @BeforeEach
    fun prepare() {
        val assets = mock<AssetManager>()
        whenever(context.assets).thenReturn(assets)
        whenever(assets.open(any())).thenAnswer { File("src/main/assets", it.getArgument<String>(0)).inputStream() }
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
        whenever(settings.decodeBool(any(), any())).thenAnswer {
            settingsValues[it.getArgument(0)]?.toBoolean() ?: it.getArgument<Boolean>(1)
        }
        whenever(settings.decodeString(any(), anyOrNull())).thenAnswer {
            settingsValues[it.getArgument(0)] ?: it.getArgument<String?>(1)
        }
        whenever(settings.decodeStringSet(AppConfig.PREF_PER_APP_PROXY_SET)).thenAnswer { chosenApps }
    }

    private fun <T> onAndroid(block: () -> T): T = mockStatic(Log::class.java).use {
        mockStatic(TextUtils::class.java).use { text ->
            text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
            block()
        }
    }

    private fun start() = onAndroid { SettingsManager.initApp(context) }

    /** The storage of 1.1.1, which knows nothing of the records. */
    private fun storeCommon(rules: String?, apps: Set<String> = emptySet(), url: String = "") {
        listOf("provider", DEFAULT_SUBSCRIPTION_ID).forEach {
            SubscriptionStore.encodeSubscription(it, SubscriptionItem(remarks = it, url = if (it == "provider") "https://x.test/s" else ""))
        }
        if (rules != null) settingsValues[AppConfig.PREF_ROUTING_RULESET] = rules
        chosenApps = apps.toMutableSet()
        settingsValues[AppConfig.PREF_PER_APP_PROXY] = apps.isNotEmpty().toString()
        settingsValues[AppConfig.PREF_BYPASS_APPS] = "true"
        settingsValues[AppConfig.PREF_SPLIT_APP_LIST_URL] = url
    }

    private val ownRules = """[{"id":"1","remarks":"own","outboundTag":"direct","domain":["domain:own.test"]}]"""

    @Test
    fun aGroupWithoutARecordHasTheCommonSettings() {
        storeCommon(ownRules, setOf("org.example.bank"))

        assertEquals(listOf("own"), GroupSettings.rules("provider").rules.map { it.remarks })
        assertEquals(
            GroupApps(enabled = true, bypass = true, packages = setOf("org.example.bank"), isProtected = true),
            GroupSettings.apps("provider"),
        )
    }

    @Test
    fun everyGroupStartsWithACopyAndTheCommonSettingsStay() {
        storeCommon(ownRules, setOf("org.example.bank"))
        val common = settingsValues[AppConfig.PREF_ROUTING_RULESET]

        start()

        listOf("provider", DEFAULT_SUBSCRIPTION_ID).forEach {
            assertTrue(GroupSettings.isInitialized(it))
            assertEquals(listOf("own"), GroupSettings.rules(it).rules.map { rule -> rule.remarks })
            // Made by hand, so an address of the provider must not replace them.
            assertTrue(GroupSettings.rules(it).isProtected)
            assertTrue(GroupSettings.apps(it).isProtected)
        }
        assertEquals(common, settingsValues[AppConfig.PREF_ROUTING_RULESET])

        val records = settingsValues.toMap()
        start()
        assertEquals(records, settingsValues.toMap())
    }

    @Test
    fun whatTheUserDidNotTouchIsOpenToUpdates() {
        storeCommon(rules = null, apps = setOf("org.example.bank"), url = "https://lists.test/apps")

        start()

        val rules = GroupSettings.rules("provider")
        assertFalse(rules.isProtected)
        assertEquals(RoutingType.WHITE_RUSSIA, onAndroid { SettingsManager.currentRoutingPreset(context, "provider") })
        val apps = GroupSettings.apps("provider")
        assertFalse(apps.isProtected)
        assertTrue(apps.urlByUser)
        assertEquals("https://lists.test/apps", apps.url)
    }

    @Test
    fun theStoredDataOf111KeepsItsRulesInEveryGroup() {
        StoredData.copyTo("MAIN", mainValues)
        StoredData.copyTo("SUB", subValues)
        StoredData.copyTo("PROFILE_FULL_CONFIG", profileValues)
        StoredData.copyTo("SETTING", settingsValues)
        val before = MmkvManager.decodeRoutingRulesets()

        start()

        SubscriptionStore.decodeSubsList().forEach { assertEquals(before, GroupSettings.rules(it).rules, it) }
    }

    @Test
    fun aChangeStaysInItsGroupAndProtectsIt() {
        storeCommon(ownRules)

        onAndroid { SettingsManager.resetRoutingRulesetsFromPresets(context, "provider", RoutingType.GLOBAL) }
        GroupSettings.updateApps("provider") { it.copy(enabled = true, packages = setOf("a.b")) }

        assertEquals(RoutingType.GLOBAL, onAndroid { SettingsManager.currentRoutingPreset(context, "provider") })
        assertTrue(GroupSettings.rules("provider").isProtected)
        assertEquals(listOf("own"), GroupSettings.rules(DEFAULT_SUBSCRIPTION_ID).rules.map { it.remarks })
        assertTrue(GroupSettings.apps(DEFAULT_SUBSCRIPTION_ID).packages.isEmpty())
    }

    @Test
    fun aPresetThatCannotBeReadOrStoredIsNoSuccess() {
        assertTrue(onAndroid { SettingsManager.resetRoutingRulesetsFromPresets(context, "provider", RoutingType.GLOBAL) })
        val before = settingsValues.toMap()

        whenever(settings.encode(any<String>(), any<String>())).thenReturn(false)
        assertFalse(onAndroid { SettingsManager.resetRoutingRulesetsFromPresets(context, "provider", RoutingType.BLACK) })
        whenever(context.assets.open(any())).thenThrow(FileNotFoundException())
        assertFalse(onAndroid { SettingsManager.resetRoutingRulesetsFromPresets(context, "provider", RoutingType.WHITE) })
        assertEquals(before, settingsValues)
    }

    @Test
    fun aBrokenRecordReadsAsTheCommonSettings() {
        storeCommon(ownRules)
        settingsValues[AppConfig.PREF_GROUP_RULES_PREFIX + "provider"] = "{broken"

        assertEquals(listOf("own"), onAndroid { GroupSettings.rules("provider") }.rules.map { it.remarks })
    }

    @Test
    fun aNewSubscriptionStartsWithRussiaAndAllApps() {
        storeCommon(ownRules, setOf("org.example.bank"))

        val id = onAndroid { SettingsManager.createSubscription(SubscriptionItem(remarks = "New", url = "https://n.test/s"), context) }

        assertEquals(RoutingType.WHITE_RUSSIA, onAndroid { SettingsManager.currentRoutingPreset(context, id) })
        assertFalse(GroupSettings.rules(id).isProtected)
        assertEquals(GroupApps(), GroupSettings.apps(id))
        assertEquals("New", SubscriptionStore.decodeSubscription(id)?.remarks)
        assertEquals(DEFAULT_SUBSCRIPTION_ID, SubscriptionStore.decodeSubsList().last())

        SubscriptionStore.removeSubscription(id)
        assertNull(settingsValues.keys.find { it.endsWith(id) })
    }

    @Test
    fun aServerWorksByTheRulesOfItsOwnGroup() {
        storeCommon(ownRules)
        GroupSettings.updateRules("provider") {
            it.copy(rules = listOf(RulesetItem(id = "2", remarks = "theirs", outboundTag = "block", domain = listOf("domain:ads.test"))))
        }
        fun server(group: String) = ProfileItem(configType = EConfigType.SOCKS, subscriptionId = group, remarks = "s", server = "192.0.2.1", serverPort = "1")
        fun rulesOf(group: String) = onAndroid { CoreConfigContextBuilder.build(context, "s", server(group)) }!!

        assertEquals(listOf("theirs"), rulesOf("provider").routingRules.map { it.remarks })
        assertEquals(listOf("block"), rulesOf("provider").routingDomainRules.map { it.outboundTag })
        // A server without a subscription is one of "Manual".
        listOf("", DEFAULT_SUBSCRIPTION_ID).forEach { assertEquals(listOf("own"), rulesOf(it).routingRules.map { rule -> rule.remarks }) }
    }

    @Test
    fun theGroupOfTheSelectedServerIsInForce() {
        assertEquals(DEFAULT_SUBSCRIPTION_ID, GroupSettings.activeGroupId())
        profileValues["s"] = JsonUtil.toJson(ProfileItem(configType = EConfigType.SOCKS, subscriptionId = "provider"))
        mainValues["SELECTED_SERVER"] = "s"
        assertEquals("provider", GroupSettings.activeGroupId())
        profileValues["s"] = JsonUtil.toJson(ProfileItem(configType = EConfigType.SOCKS, subscriptionId = ""))
        assertEquals(DEFAULT_SUBSCRIPTION_ID, GroupSettings.activeGroupId())
    }
}
