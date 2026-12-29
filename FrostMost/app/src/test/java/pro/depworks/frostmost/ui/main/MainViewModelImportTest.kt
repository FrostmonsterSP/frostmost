package pro.depworks.frostmost.ui.main

import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.RoutingType

/** What the app does with text and links the user brings: where they go, what is asked first and what a failure leaves. */
class MainViewModelImportTest : MainViewModelTestCase() {
    private val url = "https://new.example.com/sub"
    private val added = SubscriptionCache("new", SubscriptionItem(remarks = "New", url = url))
    private val rules = """[{"remarks":"Direct","outboundTag":"direct","domain":["domain:example.com"]}]"""

    private val MainViewModel.state get() = uiState.value

    private fun TestScope.act(viewModel: MainViewModel, vararg actions: MainAction): List<String> =
        messages(viewModel, *actions)

    /** No subscription and no server: the screen of the first run. */
    private fun nothingStored() {
        whenever(data.getSubscriptions()).thenReturn(emptyList())
        whenever(data.getServerGuidList(any())).thenReturn(emptyList())
    }

    private fun accepts(result: SubscriptionImportResult) {
        whenever(data.isValidSubUrl(url)).thenReturn(true)
        whenever(data.importSubscriptionUrl(url)).thenAnswer {
            if (result is SubscriptionImportResult.Added) {
                val stored = data.getSubscriptions() + added
                whenever(data.getSubscriptions()).thenReturn(stored)
            }
            result
        }
    }

    @Test
    fun theFirstSubscriptionOfALinkIsAddedWithoutAQuestion() = run("") { viewModel ->
        nothingStored()
        accepts(SubscriptionImportResult.Added("new"))
        assertEquals(
            listOf("${R.string.home_import_subscription_added}"),
            act(viewModel, MainAction.OpenLink(url)),
        )
        assertEquals("new", viewModel.state.selectedGroupId)
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
        verify(data, never()).previewSubscriptionTitle(any())
        verify(data, never()).startService(any())
    }

    @Test
    fun aFailedFirstImportKeepsItsAddressAndCanBeRepeated() = run("") { viewModel ->
        nothingStored()
        accepts(SubscriptionImportResult.DownloadFailed)
        assertEquals(emptyList<String>(), act(viewModel, MainAction.OpenLink(url)))
        assertEquals(HomeImportState.Failed(url, SubscriptionFailure.DOWNLOAD), viewModel.state.importState)
        assertNull(viewModel.state.importDraft)

        accepts(SubscriptionImportResult.Added("new"))
        act(viewModel, MainAction.RetryImport)
        verify(data, times(2)).importSubscriptionUrl(url)
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
        assertEquals("new", viewModel.state.selectedGroupId)
    }

    @Test
    fun aLaterFailedImportReturnsItsAddressToTheAddWindow() = run("provider") { viewModel ->
        accepts(SubscriptionImportResult.NoServers)
        act(viewModel, MainAction.ApplyImport(url))
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
        assertEquals(url, viewModel.state.importDraft)
        assertEquals(SubscriptionFailure.NO_SERVERS, viewModel.state.importDraftFailure)
        assertEquals("provider", viewModel.state.selectedGroupId)

        act(viewModel, MainAction.ClearImportDraft)
        assertNull(viewModel.state.importDraft)
        assertNull(viewModel.state.importDraftFailure)
    }

    @Test
    fun aLinkAsksFirstWhenThereAreSubscriptions() = run("provider") { viewModel ->
        accepts(SubscriptionImportResult.Added("new"))
        whenever(data.previewSubscriptionTitle(url)).thenReturn("Title")
        act(viewModel, MainAction.OpenLink(url))
        assertEquals(HomeImportState.Confirm(url, "Title"), viewModel.state.importState)
        verify(data, never()).importSubscriptionUrl(any())

        act(viewModel, MainAction.ConfirmLink)
        verify(data).importSubscriptionUrl(url)
        assertEquals("new", viewModel.state.selectedGroupId)
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
    }

    @Test
    fun aRefusedLinkAddsNothing() = run("provider") { viewModel ->
        act(viewModel, MainAction.OpenLink(url), MainAction.DismissLink)
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
        verify(data, never()).importSubscriptionUrl(any())
    }

    @Test
    fun aLinkOfAStoredSubscriptionOpensIt() = run(DEFAULT_SUBSCRIPTION_ID) { viewModel ->
        assertEquals(
            listOf("${R.string.home_import_subscription_exists}"),
            act(viewModel, MainAction.OpenLink("https://x.y/z")),
        )
        assertEquals("provider", viewModel.state.selectedGroupId)
        verify(data, never()).previewSubscriptionTitle(any())
        verify(data, never()).importSubscriptionUrl(any())
    }

    @Test
    fun anInsecureAddressIsRefused() = run("provider") { viewModel ->
        whenever(data.isValidSubUrl(url)).thenReturn(false)
        assertEquals(
            listOf("${R.string.home_import_insecure_url}"),
            act(viewModel, MainAction.ApplyImport(url)),
        )
        verify(data, never()).importSubscriptionUrl(any())
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
    }

    @Test
    fun aServerGoesToManualWhateverCardIsOpen() = run("provider") { viewModel ->
        val server = "socks://dXNlcjpwYXNz@192.0.2.1:1080#Own"
        wheneverBlocking { data.importBatchConfig(any(), any(), any()) }.thenReturn(1 to 0)
        act(viewModel, MainAction.ApplyImport(server))
        verifyBlocking(data) { importBatchConfig(server, DEFAULT_SUBSCRIPTION_ID, true) }
        assertEquals(DEFAULT_SUBSCRIPTION_ID, viewModel.state.selectedGroupId)
    }

    @Test
    fun textWithoutAServerIsToldAndChangesNothing() = run("provider") { viewModel ->
        wheneverBlocking { data.importBatchConfig(any(), any(), any()) }.thenReturn(0 to 0)
        assertEquals(
            listOf("${R.string.home_import_nothing_added}", "${R.string.home_import_invalid}"),
            act(viewModel, MainAction.ApplyImport("socks://broken"), MainAction.ApplyImport("{broken")),
        )
        assertEquals("provider", viewModel.state.selectedGroupId)
    }

    @Test
    fun rulesReplaceThoseOfTheShownGroupOnlyWhenConfirmed() = run("provider") { viewModel ->
        whenever(data.resetRoutingRulesets(any(), any())).thenReturn(true)
        act(viewModel, MainAction.ApplyImport(rules))
        assertEquals(PendingRules.Import("provider", rules), viewModel.state.pendingRules)
        verify(data, never()).resetRoutingRulesets(any(), any())

        assertEquals(listOf("${R.string.toast_success}"), act(viewModel, MainAction.ConfirmRules))
        verify(data).resetRoutingRulesets("provider", rules)
        assertNull(viewModel.state.pendingRules)
    }

    @Test
    fun rulesOfALinkAreAddedAndRestartOnlyTheVpnOfTheirGroup() = run("provider") { viewModel ->
        serviceRuns()
        whenever(data.downloadRoutingRuleset(url)).thenReturn(rules)
        whenever(data.addRoutingRulesets("provider", rules)).thenReturn(true)
        whenever(data.isActiveGroup("provider")).thenReturn(false, true)
        act(viewModel, MainAction.OpenRoutingLink(url))
        assertEquals(PendingRules.AddRouting("provider", rules), viewModel.state.pendingRules)
        act(viewModel, MainAction.ConfirmRules)
        verify(data, never()).restartService(any())

        act(viewModel, MainAction.OpenRoutingLink(url), MainAction.ConfirmRules)
        verify(data, times(2)).addRoutingRulesets("provider", rules)
        verify(data).restartService(any())
    }

    @Test
    fun rulesThatCannotBeUsedAreToldAndRestartNothing() = run("provider") { viewModel ->
        serviceRuns()
        whenever(data.isActiveGroup("provider")).thenReturn(true)
        assertEquals(
            listOf("${R.string.home_import_rules_failed}"),
            act(viewModel, MainAction.OpenRoutingLink(url)),
        )
        assertNull(viewModel.state.pendingRules)

        whenever(data.downloadRoutingRuleset(url)).thenReturn("[]")
        assertEquals(
            listOf("${R.string.home_import_rules_failed}"),
            act(viewModel, MainAction.OpenRoutingLink(url), MainAction.ConfirmRules),
        )
        verify(data, never()).restartService(any())
    }

    @Test
    fun aPresetIsASuccessOnlyWhenItWasApplied() = run("provider") { viewModel ->
        serviceRuns()
        whenever(data.isActiveGroup("provider")).thenReturn(true)
        val preset = MainAction.ApplyRoutingPreset("provider", RoutingType.GLOBAL)
        whenever(data.applyRoutingPreset("provider", RoutingType.GLOBAL)).thenReturn(false, true)
        assertEquals(listOf("${R.string.home_import_rules_failed}"), act(viewModel, preset, MainAction.ConfirmRules))
        verify(data, never()).restartService(any())

        assertEquals(listOf("${R.string.toast_success}"), act(viewModel, preset, MainAction.ConfirmRules))
        verify(data).restartService(any())
    }

    @Test
    fun appsOfALinkLeaveTheVpnOnlyWhenConfirmed() = run("provider") { viewModel ->
        whenever(data.downloadTextContent(url)).thenReturn("com.example.one\nnot a name\ncom.example.two\n")
        whenever(data.applyBypassApps(any(), any())).thenReturn(true)
        act(viewModel, MainAction.OpenSplitLink(url))
        assertEquals(
            PendingRules.BypassApps("provider", listOf("com.example.one", "com.example.two"), skipped = 1),
            viewModel.state.pendingRules,
        )
        verify(data, never()).applyBypassApps(any(), any())

        act(viewModel, MainAction.ConfirmRules)
        verify(data).applyBypassApps("provider", setOf("com.example.one", "com.example.two"))
    }

    @Test
    fun refusedRulesAreForgotten() = run("provider") { viewModel ->
        act(viewModel, MainAction.ApplyImport(rules), MainAction.DismissRules, MainAction.ConfirmRules)
        assertNull(viewModel.state.pendingRules)
        verify(data, never()).resetRoutingRulesets(any(), any())
    }

    /** Two links in a row: the question of the first must not appear over the one the user opened last. */
    @Test
    fun aLaterLinkReplacesTheOneBeforeIt() = run("provider") { viewModel ->
        whenever(data.downloadRoutingRuleset(url)).thenReturn(rules)
        viewModel.onAction(MainAction.OpenLink(url))
        viewModel.onAction(MainAction.OpenRoutingLink(url))
        testScheduler.advanceUntilIdle()
        assertEquals(HomeImportState.Idle, viewModel.state.importState)
        assertEquals(PendingRules.AddRouting("provider", rules), viewModel.state.pendingRules)
        verify(data, never()).previewSubscriptionTitle(any())
    }
}
