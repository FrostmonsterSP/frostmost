package pro.depworks.frostmost.ui.perappproxy

import android.content.Context
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.MmkvStorageTestCase

// ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
class PerAppProxyImportTest : MmkvStorageTestCase() {
    private val scheduler = TestCoroutineScheduler()

    @Test
    fun pastedListWaitsForAChoice() = withViewModel { viewModel, _ ->
        viewModel.importSelection("com.example.new")
        settle(viewModel)

        assertEquals(setOf("com.example.new"), viewModel.pendingImport.value)
        assertEquals(setOf("com.example.old"), viewModel.blacklist.value)

        viewModel.dismissImport()
        assertNull(viewModel.pendingImport.value)
        assertEquals(setOf("com.example.old"), viewModel.blacklist.value)
    }

    @Test
    fun addKeepsTheSelectionAndReplaceDropsIt() = withViewModel { viewModel, _ ->
        viewModel.applyImport(setOf("com.example.new"), replace = false)
        assertEquals(setOf("com.example.old", "com.example.new"), viewModel.blacklist.value)

        viewModel.applyImport(setOf("com.example.other"), replace = true)
        assertEquals(setOf("com.example.other"), viewModel.blacklist.value)
        assertTrue(viewModel.perAppProxyEnabled.value)
    }

    @Test
    fun listOfThePrecedingReleaseDoesNotChangeTheMode() = withViewModel { viewModel, _ ->
        viewModel.importSelection("true\ncom.example.new")
        settle(viewModel)
        viewModel.applyImport(viewModel.pendingImport.value!!, replace = true)

        assertEquals(setOf("com.example.new"), viewModel.blacklist.value)
        assertFalse(viewModel.bypassApps.value)
    }

    @Test
    fun textWithoutAListReportsAnErrorAndKeepsTheSelection() = withViewModel { viewModel, localized ->
        viewModel.importSelection("hello")
        settle(viewModel)

        verify(localized).getString(R.string.per_app_import_failed)
        assertNull(viewModel.pendingImport.value)
        assertEquals(setOf("com.example.old"), viewModel.blacklist.value)
    }

    /** The list is read on another thread; its result comes back to the main dispatcher on this one. */
    private fun settle(viewModel: PerAppProxyViewModel) {
        val deadline = System.nanoTime() + WAIT_NANOS
        do {
            scheduler.runCurrent()
            Thread.sleep(1)
        } while (viewModel.isLoading.value && System.nanoTime() < deadline)
        assertFalse(viewModel.isLoading.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withViewModel(block: (PerAppProxyViewModel, Context) -> Unit) {
        val app = mock<FrostMostApplication>()
        val localized = mock<Context>()
        whenever(settings.decodeStringSet(AppConfig.PREF_PER_APP_PROXY_SET)).thenReturn(mutableSetOf("com.example.old"))
        whenever(localized.getString(R.string.per_app_import_failed)).thenReturn("no list")
        Dispatchers.setMain(StandardTestDispatcher(scheduler))
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(any()) }.thenReturn(localized)
                block(PerAppProxyViewModel(app), localized)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val WAIT_NANOS = 5_000_000_000L
    }
}
