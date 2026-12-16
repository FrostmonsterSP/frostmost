package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever

class RemovalConfirmationTest : MmkvStorageTestCase() {

    @Test
    fun deletionAsksFirstUntilTheUserDecidesOtherwise() {
        whenever(settings.decodeBool(eq(AppConfig.PREF_CONFIRM_REMOVE), any())).thenAnswer { it.getArgument<Boolean>(1) }

        assertTrue(SettingsManager.confirmsRemoval())
    }

    @Test
    fun anExplicitOffIsKept() {
        whenever(settings.decodeBool(eq(AppConfig.PREF_CONFIRM_REMOVE), any())).thenReturn(false)

        assertFalse(SettingsManager.confirmsRemoval())
    }
}
