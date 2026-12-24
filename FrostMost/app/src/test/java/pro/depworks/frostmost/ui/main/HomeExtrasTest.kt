package pro.depworks.frostmost.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import pro.depworks.frostmost.dto.ConnectionSpeed

class HomeExtrasTest {
    private fun row(guid: String, delay: Long) = ServerRowUiModel(guid, mock(), guid, "", "", delay, "")
    private fun picked(rows: List<ServerRowUiModel>, selected: String?, held: List<String> = emptyList()) =
        otherServers(rows, selected, held).map { it.guid }

    @Test
    fun theFastestOtherServersAreOffered() {
        val rows = listOf(row("a", 20), row("b", 300), row("c", 0), row("d", 50))
        assertEquals(listOf("d", "b"), picked(rows, "a"))
        assertEquals(listOf("a", "d"), picked(rows, null))
    }

    @Test
    fun untestedServersComeBeforeThoseThatDidNotAnswer() {
        assertEquals(listOf("c", "d"), picked(listOf(row("b", -1), row("c", 0), row("d", 0)), "a"))
        assertEquals(listOf("d", "b"), picked(listOf(row("b", -1), row("d", 0)), "a"))
    }

    @Test
    fun aGroupWithoutOtherServersOffersNone() {
        assertEquals(emptyList<String>(), picked(emptyList(), null))
        assertEquals(emptyList<String>(), picked(listOf(row("a", 20)), "a"))
    }

    @Test
    fun tilesStayWhileATestRuns() {
        val rows = listOf(row("a", 0), row("b", 0), row("c", 0), row("d", 10))
        assertEquals(listOf("c", "b"), picked(rows, "a", held = listOf("c", "b")))
    }

    @Test
    fun heldTilesAreReplacedWhenOneIsGoneOrSelected() {
        val rows = listOf(row("a", 0), row("b", 30), row("d", 10))
        assertEquals(listOf("d", "b"), picked(rows, "a", held = listOf("gone", "b")))
        assertEquals(listOf("d", "a"), picked(rows, "b", held = listOf("a", "b")))
    }

    @Test
    fun speedKeepsTheHistoryOfOneConnection() {
        val first = null.withSample(ConnectionSpeed(1, 10, startedAtElapsedMillis = 5))
        val second = first.withSample(ConnectionSpeed(2, 20, startedAtElapsedMillis = 5))
        assertEquals(HomeSpeed(2, 20, 5, listOf(10, 20)), second)
        assertEquals(listOf(30L), second.withSample(ConnectionSpeed(3, 30, startedAtElapsedMillis = 9)).history)
    }

    @Test
    fun speedHistoryIsBounded() {
        val speed = (1L..100L).fold(null as HomeSpeed?) { speed, value -> speed.withSample(ConnectionSpeed(0, value, 5)) }
        assertEquals((61L..100L).toList(), speed?.history)
    }

    @Test
    fun uptimeCountsFromTheCoreStart() {
        assertEquals(12L, uptimeSeconds(startedAtElapsedMillis = 1_000, nowElapsedMillis = 13_900))
        assertEquals(0L, uptimeSeconds(startedAtElapsedMillis = 5_000, nowElapsedMillis = 4_000))
        assertNull(uptimeSeconds(null, 1_000))
        assertNull(uptimeSeconds(0L, 1_000))
    }
}
