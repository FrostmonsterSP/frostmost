package pro.depworks.frostmost.ui.compose

import androidx.compose.runtime.MutableState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pro.depworks.frostmost.handler.AppSetting
import pro.depworks.frostmost.handler.InMemoryStorage
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SwitchSetting
import pro.depworks.frostmost.handler.TextSetting
import pro.depworks.frostmost.ui.ComposeTestCase

/** A value of the settings page is stored as soon as it changes, and only then. */
class RememberSettingTest : ComposeTestCase() {
    private val switch = SwitchSetting("test_switch") { true }
    private val text = TextSetting("test_text", restartsCore = false) { "default" }

    @Before
    fun prepare() {
        InMemoryStorage.install()
        SettingsChangeManager.consumeRestartService()
        SettingsChangeManager.consumeSetupGroupTab()
    }

    private fun <T : Any> show(setting: AppSetting<T>): MutableState<T> {
        lateinit var state: MutableState<T>
        compose.setContent { state = rememberSetting(setting) }
        compose.waitForIdle()
        return state
    }

    private fun <T> MutableState<T>.change(value: T) {
        compose.runOnIdle { this.value = value }
        compose.waitForIdle()
    }

    @Test
    fun anUntouchedSettingShowsItsDefaultAndWritesNothing() {
        assertEquals("default", show(text).value)
        assertEquals(null, MmkvManager.decodeSettingsString("test_text"))
        assertEquals(false, SettingsChangeManager.consumeSetupGroupTab())
    }

    @Test
    fun aStoredValueIsShown() {
        MmkvManager.encodeSettings("test_switch", false)
        assertEquals(false, show(switch).value)
    }

    @Test
    fun aChangedSwitchIsStoredAndReported() {
        val state = show(switch)
        state.change(false)
        assertEquals(false, MmkvManager.decodeSettingsBool("test_switch", true))
        assertEquals(true, SettingsChangeManager.consumeSetupGroupTab())
        assertEquals(true, SettingsChangeManager.consumeRestartService())
    }

    @Test
    fun aChangedTextIsStoredAndCanBeEmptied() {
        val state = show(text)
        state.change("one")
        assertEquals("one", MmkvManager.decodeSettingsString("test_text"))
        state.change("")
        assertEquals("", MmkvManager.decodeSettingsString("test_text"))
    }
}
