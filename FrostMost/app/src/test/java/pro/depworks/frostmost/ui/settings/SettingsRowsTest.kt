package pro.depworks.frostmost.ui.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsRowsTest {
    @Test
    fun aSettingIsFoundByItsNameOrItsExplanation() {
        assertTrue(settingMatches("тема", "Тема оформления", null))
        assertTrue(settingMatches("ТРАФИК", "Показывать скорость", "Значок указывает, какой трафик преобладает"))
        assertTrue(settingMatches("vpn dns", "DNS для VPN", null))
        assertFalse(settingMatches("dns тема", "DNS для VPN", null))
    }

    @Test
    fun theSearchLeavesOnlySectionsWithAMatch() {
        val texts = mapOf(1 to "Вид", 2 to "Тема", 3 to "Язык", 4 to "Как в системе")
        val section = settingsSection(1) {
            row(2, 4) {}
            row(3) {}
        }
        assertEquals(listOf(2), section.matching("тема", texts::getValue)?.rows?.map { it.title })
        assertEquals(listOf(2), section.matching("систем", texts::getValue)?.rows?.map { it.title })
        // The title of a section is not a setting.
        assertNull(section.matching("вид", texts::getValue))
    }
}
