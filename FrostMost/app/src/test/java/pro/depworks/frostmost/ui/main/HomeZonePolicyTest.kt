package pro.depworks.frostmost.ui.main

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HomeZonePolicyTest {
    @Test
    fun televisionUsesColumnsWhenBothDimensionsFit() {
        assertEquals(HomeZonePolicy.TelevisionColumns, homeZonePolicy(true, 840.dp, 360.dp))
        assertEquals(HomeZonePolicy.TelevisionColumns, homeZonePolicy(true, 960.dp, 540.dp))
    }

    @Test
    fun televisionUsesStackedLayoutInConstrainedWindows() {
        assertEquals(HomeZonePolicy.Fixed, homeZonePolicy(true, 839.dp, 540.dp))
        assertEquals(HomeZonePolicy.ScrollAll, homeZonePolicy(true, 960.dp, 359.dp))
    }

    @Test
    fun otherDevicesChooseStackedLayoutByHeight() {
        assertEquals(HomeZonePolicy.Fixed, homeZonePolicy(false, 960.dp, 480.dp))
        assertEquals(HomeZonePolicy.ScrollAll, homeZonePolicy(false, 960.dp, 479.dp))
    }
}
