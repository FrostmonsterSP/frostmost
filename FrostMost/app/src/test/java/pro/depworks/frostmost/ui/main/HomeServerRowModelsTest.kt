package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HomeServerRowModelsTest {

    private fun row(
        typeDescription: String = "VMess / ws / tls",
        server: String? = "1.2.3.4",
        serverPort: String? = "443",
    ) = ServerRowUiModel(
        guid = "g",
        profile = ProfileItem(configType = EConfigType.VMESS).apply {
            this.server = server
            this.serverPort = serverPort
        },
        remarks = "r",
        statistics = "s",
        typeDescription = typeDescription,
        testDelayMillis = 0L,
        subscriptionBadge = "",
    )

    @Test fun modalSearchMatchesProfileFieldsWithoutChangingTheGroup() {
        val first = row(server = "north.example").copy(guid = "one", remarks = "Москва").also {
            it.profile.description = "Transit"
        }
        val second = row(server = "south.example").copy(guid = "two", remarks = "Berlin")
        val rows = listOf(first, second)
        assertEquals(listOf(first), searchServerRows(rows, "  москва "))
        assertEquals(listOf(first), searchServerRows(rows, "transit"))
        assertEquals(listOf(second), searchServerRows(rows, "^south"))
        assertEquals(rows, searchServerRows(rows, "vmess"))
        assertEquals(rows, searchServerRows(rows, "["))
        assertEquals(rows, searchServerRows(rows, "  "))
        assertEquals(emptyList<ServerRowUiModel>(), searchServerRows(rows, "absent"))
        assertEquals(emptyList<ServerRowUiModel>(), searchServerRows(emptyList(), "north"))
        assertEquals(listOf("one", "two"), rows.map { it.guid })
    }

    @Test fun latencyToneBoundaries() {
        assertEquals(ServerLatencyTone.Unknown, serverLatencyTone(-1L))
        assertEquals(ServerLatencyTone.Unknown, serverLatencyTone(0L))
        assertEquals(ServerLatencyTone.Fast, serverLatencyTone(1L))
        assertEquals(ServerLatencyTone.Fast, serverLatencyTone(300L))
        assertEquals(ServerLatencyTone.Medium, serverLatencyTone(301L))
        assertEquals(ServerLatencyTone.Medium, serverLatencyTone(800L))
        assertEquals(ServerLatencyTone.Slow, serverLatencyTone(801L))
    }

}
