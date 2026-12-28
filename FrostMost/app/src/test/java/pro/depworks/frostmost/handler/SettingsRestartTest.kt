package pro.depworks.frostmost.handler

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import pro.depworks.frostmost.AppConfig

/** A restart breaks every connection of the user, so only a setting the core reads may ask for one. */
class SettingsRestartTest {
    @BeforeEach
    @AfterEach
    fun forget() {
        SettingsChangeManager.consumeRestartService()
        SettingsChangeManager.consumeSetupGroupTab()
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            AppConfig.PREF_UPDATE_SUBSCRIPTION,
            AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION,
            AppConfig.PREF_AUTO_SORT_AFTER_TEST,
            AppConfig.PREF_CONFIRM_REMOVE,
        ]
    )
    fun aSettingTheCoreDoesNotReadLeavesTheVpnAlone(key: String) {
        SettingsChangeManager.notifySettingChanged(key)
        assertEquals(false, SettingsChangeManager.consumeRestartService())
    }

    @ParameterizedTest
    @ValueSource(strings = [AppConfig.PREF_MUX_ENABLED, AppConfig.PREF_REMOTE_DNS, AppConfig.PREF_DELAY_TEST_URL])
    fun aSettingTheCoreReadsRestartsIt(key: String) {
        SettingsChangeManager.notifySettingChanged(key)
        assertEquals(true, SettingsChangeManager.consumeRestartService())
    }
}
