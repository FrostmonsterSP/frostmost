package pro.depworks.frostmost.ui.main

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.ui.compose.FrostWindowClass
import pro.depworks.frostmost.ui.compose.frostWindowClass
import pro.depworks.frostmost.ui.settings.settingsColumns

class HomeZonePolicyTest {
    @Test
    fun windowControlsNavigationAndHomeLayout() {
        assertEquals(FrostWindowClass.Compact, frostWindowClass(599.dp))
        assertEquals(FrostWindowClass.Medium, frostWindowClass(600.dp))
        assertEquals(FrostWindowClass.Medium, frostWindowClass(839.dp))
        assertEquals(FrostWindowClass.Expanded, frostWindowClass(840.dp))
        assertEquals(HomeZonePolicy.Columns, homeZonePolicy(frostWindowClass(840.dp), 360.dp))
        assertEquals(HomeZonePolicy.Fixed, homeZonePolicy(frostWindowClass(839.dp), 480.dp))
        assertEquals(HomeZonePolicy.ScrollAll, homeZonePolicy(FrostWindowClass.Medium, 700.dp, true))
        assertEquals(HomeZonePolicy.ScrollAll, homeZonePolicy(frostWindowClass(420.dp), 479.dp))
    }

    @Test
    fun settingsUseActualInnerWidth() {
        assertEquals(1, settingsColumns(735.dp))
        assertEquals(2, settingsColumns(736.dp))
    }
}
