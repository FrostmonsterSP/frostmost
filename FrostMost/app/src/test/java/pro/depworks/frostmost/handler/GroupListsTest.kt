package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.util.JsonUtil

/** Lists that come from an address: the user's choice is kept, and a bad answer changes nothing. */
class GroupListsTest : MmkvStorageTestCase() {
    private val rulesUrl = "https://lists.test/rules.json"
    private val appsUrl = "https://lists.test/apps.txt"
    private val rules = """[{"remarks":"theirs","outboundTag":"direct","domain":["domain:a.test"],"locked":true}]"""

    private fun <T> quietly(block: () -> T): T = mockStatic(Log::class.java).use { block() }

    private fun offer() = GroupLists.offer("p", rulesUrl, appsUrl)

    @Test
    fun onlyAnHttpsAddressIsTaken() {
        listOf(null, "", "http://lists.test/a", "https://", "file:///a", "lists.test").forEach {
            GroupLists.offer("p", it, it)
            assertEquals("", GroupSettings.rules("p").url)
            assertEquals("", GroupSettings.apps("p").url)
        }
        listOf("http://lists.test/a", "https://", "words").forEach {
            assertFalse(GroupLists.setRulesUrl("p", it))
            assertFalse(GroupLists.setAppsUrl("p", it))
        }
        offer()
        assertEquals(rulesUrl, GroupSettings.rules("p").url)
        assertEquals(appsUrl, GroupSettings.apps("p").url)
    }

    @Test
    fun anAddressOfTheUserStaysUntilItIsErased() {
        assertTrue(GroupLists.setRulesUrl("p", " https://mine.test/r "))
        offer()
        assertEquals("https://mine.test/r", GroupSettings.rules("p").url)

        assertTrue(GroupLists.setRulesUrl("p", ""))
        offer()
        assertEquals(rulesUrl, GroupSettings.rules("p").url)
        // The provider has stopped sending it.
        GroupLists.offer("p", null, null)
        assertEquals("", GroupSettings.rules("p").url)
    }

    @Test
    fun savingTheProvidersAddressDoesNotMakeItTheUsers() {
        offer()
        assertTrue(GroupLists.setRulesUrl("p", rulesUrl))
        assertFalse(GroupSettings.rules("p").urlByUser)
    }

    @Test
    fun rulesReplaceTheOldOnesButNotTheLockedOnes() {
        offer()
        GroupSettings.updateRules("p") {
            it.copy(rules = listOf(RulesetItem(id = "1", remarks = "mine", locked = true), RulesetItem(id = "2", remarks = "old")))
        }

        assertEquals(ListUpdate.APPLIED, GroupLists.refreshRules("p") { rules })
        val stored = GroupSettings.rules("p").rules
        assertEquals(listOf("mine", "theirs"), stored.map { it.remarks })
        assertFalse(stored.last().locked!!)
        assertTrue(stored.all { it.id.isNotBlank() })
        // The same answer again: nothing piles up and nothing restarts.
        assertEquals(ListUpdate.UNCHANGED, GroupLists.refreshRules("p") { rules })
        assertEquals(stored, GroupSettings.rules("p").rules)
        assertFalse(GroupSettings.rules("p").isProtected)
    }

    @Test
    fun appsGoAroundTheVpn() {
        offer()
        assertEquals(ListUpdate.APPLIED, GroupLists.refreshApps("p") { "# banks\norg.example.bank\n" })
        val apps = GroupSettings.apps("p")
        assertTrue(apps.enabled && apps.bypass && !apps.isProtected)
        assertEquals(setOf("org.example.bank"), apps.packages)
        assertEquals(ListUpdate.UNCHANGED, GroupLists.refreshApps("p") { "org.example.bank" })
    }

    @Test
    fun aBadAnswerKeepsTheList() = quietly {
        offer()
        GroupLists.refreshRules("p") { rules }
        GroupLists.refreshApps("p") { "org.example.bank" }
        val before = settingsValues.toMap()

        assertEquals(ListUpdate.UNAVAILABLE, GroupLists.refreshRules("p") { null })
        assertEquals(ListUpdate.UNAVAILABLE, GroupLists.refreshApps("p") { null })
        listOf("", "[]", "[null]", "<html>", "{}", """[{"remarks":"no target"}]""", """[{"outboundTag":null}]""").forEach { answer ->
            assertEquals(ListUpdate.REJECTED, GroupLists.refreshRules("p") { answer }, answer)
        }
        listOf("", "# only a comment", "<html>", "org.example.bank\nnot a package").forEach { answer ->
            assertEquals(ListUpdate.REJECTED, GroupLists.refreshApps("p") { answer }, answer)
        }
        assertEquals(before, settingsValues.toMap())
    }

    @Test
    fun aProtectedListIsNotLoaded() {
        offer()
        GroupSettings.updateRules("p") { it.copy(isProtected = true) }
        assertEquals(ListUpdate.UNCHANGED, GroupLists.refreshRules("p") { error("loaded") })
    }

    @Test
    fun aChangeDuringTheDownloadWins() {
        offer()
        val update = GroupLists.refreshRules("p") {
            SettingsManager.saveRoutingRuleset("p", null, RulesetItem(remarks = "mine"))
            rules
        }
        assertEquals(ListUpdate.UNCHANGED, update)
        assertEquals(listOf("mine"), GroupSettings.rules("p").rules.map { it.remarks })

        val apps = GroupLists.refreshApps("p") {
            GroupLists.setAppsUrl("p", "https://mine.test/apps")
            "org.example.bank"
        }
        assertEquals(ListUpdate.UNCHANGED, apps)
        assertTrue(GroupSettings.apps("p").packages.isEmpty())
    }

    @Test
    fun onlyTheConnectedGroupRestartsTheService() {
        var restarts = 0
        fun refresh(group: String) = GroupLists.refresh(group, fetch = { if (it == appsUrl) "org.example.bank" else rules }) { restarts++ }
        profileValues["s"] = JsonUtil.toJson(ProfileItem(configType = EConfigType.SOCKS, subscriptionId = "p"))
        mainValues["SELECTED_SERVER"] = "s"
        offer()
        GroupLists.offer("other", rulesUrl, appsUrl)

        assertEquals(listOf(ListUpdate.APPLIED, ListUpdate.APPLIED), refresh("other"))
        assertEquals(0, restarts)
        refresh("p")
        assertEquals(1, restarts)
        refresh("p")
        assertEquals(1, restarts)
    }

    @Test
    fun aFailureInsideNeverReachesTheSubscription() = quietly {
        offer()
        assertEquals(listOf(ListUpdate.UNAVAILABLE), GroupLists.refresh("p", fetch = { error("no network") }) {})
    }
}
