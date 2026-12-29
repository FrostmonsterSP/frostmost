package pro.depworks.frostmost.ui.main

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.enums.RoutingType

/** A change of the rules or the apps reaches its group alone and restarts only a VPN connected to it. */
@OptIn(ExperimentalCoroutinesApi::class) // Until advanceUntilIdle is stable in coroutines-test.
class MainViewModelGroupListsTest : MainViewModelTestCase() {
    /** Connected to a server of the subscription. */
    private fun connected(check: TestScope.(MainViewModel) -> Unit) = run(shown = "provider") { viewModel ->
        whenever(data.isActiveGroup("provider")).thenReturn(true)
        serviceRuns()
        check(viewModel)
    }

    @Test
    fun rulesAreReplacedInTheirGroup() = connected { viewModel ->
        whenever(data.applyRoutingPreset(any(), any())).thenReturn(true)
        viewModel.onAction(MainAction.ApplyRoutingPreset(DEFAULT_SUBSCRIPTION_ID, RoutingType.GLOBAL))
        assertEquals(PendingRules.Preset(DEFAULT_SUBSCRIPTION_ID, RoutingType.GLOBAL), viewModel.uiState.value.pendingRules)
        viewModel.onAction(MainAction.ConfirmRules)
        testScheduler.advanceUntilIdle()
        verify(data).applyRoutingPreset(DEFAULT_SUBSCRIPTION_ID, RoutingType.GLOBAL)
        verify(data, never()).restartService(any())

        viewModel.onAction(MainAction.ApplyRoutingPreset("provider", RoutingType.GLOBAL))
        viewModel.onAction(MainAction.ConfirmRules)
        testScheduler.advanceUntilIdle()
        verify(data).restartService(any())
    }

    @Test
    fun theModeOfTheAppsRestartsOnlyItsOwnConnection() = connected { viewModel ->
        viewModel.onAction(MainAction.ApplyAppsMode(DEFAULT_SUBSCRIPTION_ID, HomeAppsMode.BYPASS))
        testScheduler.advanceUntilIdle()
        verify(data).applyAppsMode(DEFAULT_SUBSCRIPTION_ID, HomeAppsMode.BYPASS)
        verify(data, never()).restartService(any())

        viewModel.onAction(MainAction.ApplyAppsMode("provider", HomeAppsMode.ALL))
        testScheduler.advanceUntilIdle()
        verify(data).restartService(any())
    }

    @Test
    fun onlyAnAppliedUpdateRestarts() = connected { viewModel ->
        whenever(data.updateList(any(), any())).thenReturn(HomeListResult.REJECTED, HomeListResult.APPLIED)
        val action = MainAction.UpdateList("provider", HomeList.RULES)

        viewModel.onAction(action)
        assertEquals(HomeListUpdate("provider", HomeList.RULES, null), viewModel.uiState.value.listUpdate)
        testScheduler.advanceUntilIdle()
        assertEquals(HomeListResult.REJECTED, viewModel.uiState.value.listUpdate?.result)
        verify(data, never()).restartService(any())

        viewModel.onAction(action)
        testScheduler.advanceUntilIdle()
        assertEquals(HomeListResult.APPLIED, viewModel.uiState.value.listUpdate?.result)
        verify(data, times(1)).restartService(any())
    }

    @Test
    fun aWindowOpenedAgainDoesNotShowAFormerResult() = run(shown = "provider") { viewModel ->
        whenever(data.updateList(any(), any())).thenAnswer {
            viewModel.onAction(MainAction.OpenListWindow)
            HomeListResult.UNAVAILABLE
        }
        viewModel.onAction(MainAction.UpdateList("provider", HomeList.APPS))
        testScheduler.advanceUntilIdle()
        verify(data).updateList("provider", HomeList.APPS)
        assertNull(viewModel.uiState.value.listUpdate)
    }

    @Test
    fun savingAnAddressLoadsNothingAndRestartsNothing() = connected { viewModel ->
        whenever(data.saveListAddress(any(), any(), any())).thenReturn(HomeListResult.SAVED)
        viewModel.onAction(MainAction.SaveListAddress("provider", HomeList.APPS, "https://lists.test/a"))
        testScheduler.advanceUntilIdle()
        verify(data).saveListAddress("provider", HomeList.APPS, "https://lists.test/a")
        verify(data, never()).updateList(any(), any())
        verify(data, never()).protectList(any(), any(), any())
        verify(data, never()).restartService(any())
        assertEquals(HomeListUpdate("provider", HomeList.APPS, HomeListResult.SAVED), viewModel.uiState.value.listUpdate)
    }

    @Test
    fun twoListsAreUpdatedSideBySide() = run(shown = "provider") { viewModel ->
        whenever(data.updateList(any(), any())).thenReturn(HomeListResult.APPLIED)
        viewModel.onAction(MainAction.UpdateList("provider", HomeList.RULES))
        viewModel.onAction(MainAction.UpdateList("provider", HomeList.APPS))
        testScheduler.advanceUntilIdle()
        verify(data).updateList("provider", HomeList.RULES)
        verify(data).updateList("provider", HomeList.APPS)
        assertEquals(HomeListUpdate("provider", HomeList.APPS, HomeListResult.APPLIED), viewModel.uiState.value.listUpdate)
    }

    @Test
    fun aLinkWithAppsBelongsToTheShownGroup() = connected { viewModel ->
        whenever(data.downloadTextContent("https://lists.test/a")).thenReturn("org.example.bank")
        whenever(data.applyBypassApps(any(), any())).thenReturn(true)
        viewModel.onAction(MainAction.OpenSplitLink("https://lists.test/a"))
        testScheduler.advanceUntilIdle()
        assertEquals(PendingRules.BypassApps("provider", listOf("org.example.bank"), 0), viewModel.uiState.value.pendingRules)
        verify(data, never()).applyBypassApps(any(), any())

        viewModel.onAction(MainAction.ConfirmRules)
        testScheduler.advanceUntilIdle()
        verify(data).applyBypassApps("provider", setOf("org.example.bank"))
        verify(data).restartService(any())
    }

    @Test
    fun aRefusedLinkWithAppsChangesNothing() = connected { viewModel ->
        whenever(data.downloadTextContent("https://lists.test/a")).thenReturn("org.example.bank")
        viewModel.onAction(MainAction.OpenSplitLink("https://lists.test/a"))
        testScheduler.advanceUntilIdle()
        viewModel.onAction(MainAction.DismissRules)
        viewModel.onAction(MainAction.ConfirmRules)
        testScheduler.advanceUntilIdle()
        verify(data, never()).applyBypassApps(any(), any())
        verify(data, never()).restartService(any())
    }
}
