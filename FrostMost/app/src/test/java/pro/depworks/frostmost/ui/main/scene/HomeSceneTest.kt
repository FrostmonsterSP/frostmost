package pro.depworks.frostmost.ui.main.scene

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.ui.main.HomeStatus

class HomeSceneTest {
    @Test
    fun everyStateHasItsPicture() {
        val waits = SceneTarget(link = 0.56f, busy = true)
        val broken = SceneTarget(link = 0.10f, error = true, danger = true)
        val expected = mapOf(
            HomeStatus.DISCONNECTED to SceneTarget(link = 0f),
            HomeStatus.NEEDS_PERMISSION to SceneTarget(link = 0f),
            HomeStatus.CONNECTING to waits,
            HomeStatus.RECOVERING to waits,
            HomeStatus.SWITCHING to waits,
            HomeStatus.CHECKING to SceneTarget(link = 0.84f, busy = true),
            HomeStatus.CONNECTED to SceneTarget(link = 1f, lit = true),
            HomeStatus.UNREACHABLE to SceneTarget(link = 0.80f, error = true),
            HomeStatus.FAILED to broken,
            HomeStatus.LOST to broken,
        )
        assertEquals(expected, HomeStatus.entries.associateWith(::sceneTarget))
        // Nothing but a working connection closes the link or lights the page.
        assertEquals(listOf(HomeStatus.CONNECTED), HomeStatus.entries.filter { sceneTarget(it).link == 1f })
    }

    @Test
    fun theUsersChoiceWinsOverTheProvidersAndTheBridgeIsLast() {
        assertEquals(HomeSceneKind.BRIDGE, resolveScene(null))
        assertEquals(HomeSceneKind.BRIDGE, resolveScene(HOME_SCENE_AUTO))
        assertEquals(HomeSceneKind.AURORA, resolveScene(HOME_SCENE_AUTO, HomeSceneKind.AURORA))
        assertEquals(HomeSceneKind.CRYSTAL, resolveScene("crystal", HomeSceneKind.AURORA))
        assertNull(resolveScene(HOME_SCENE_NONE, HomeSceneKind.AURORA))
        // A value of a newer version is no choice, so the picture never disappears because of it.
        assertEquals(HomeSceneKind.BRIDGE, resolveScene("volcano"))
        assertEquals(HomeSceneKind.ARCHES, resolveScene("volcano", HomeSceneKind.ARCHES))
    }

    @Test
    fun aLowPlaceShowsLessSky() {
        assertEquals(112f, sceneVisibleUnits(HomeSceneKind.BRIDGE, 48f))
        assertEquals(200f, sceneVisibleUnits(HomeSceneKind.ARCHES, 40f))
        assertEquals(225f, sceneVisibleUnits(HomeSceneKind.CRYSTAL, 48f))
        HomeSceneKind.entries.forEach { assertEquals(SCENE_UNITS, sceneVisibleUnits(it, 200f), it.name) }
        assertEquals(181f, sceneVisibleUnits(HomeSceneKind.BRIDGE, 124f))
    }

    private fun run(from: HomeStatus, to: HomeStatus): Pair<SceneFrame, Float?> {
        val frame = SceneFrame().apply { snapTo(sceneTarget(from)) }
        val motion = SceneMotion(to, frame)
        var elapsed = 0f
        while (elapsed < 10_000f) {
            if (!motion.advance(elapsed)) return frame to elapsed
            elapsed += 16f
        }
        return frame to null
    }

    @Test
    fun onlyAWaitGoesOnWithoutEnd() {
        HomeStatus.entries.forEach { status ->
            val (_, end) = run(HomeStatus.DISCONNECTED, status)
            assertEquals(sceneTarget(status).busy, end == null, status.name)
        }
        // The pass of light is over within two seconds, and the page is at rest after it.
        assertTrue(run(HomeStatus.CHECKING, HomeStatus.CONNECTED).second!! < 2_000f)
    }

    @Test
    fun aFinishedMotionStandsExactlyOnItsState() {
        val (frame, _) = run(HomeStatus.CONNECTING, HomeStatus.FAILED)
        assertEquals(0.10f, frame.link)
        assertEquals(1f, frame.error)
        assertEquals(0f, frame.busy)
        assertTrue(frame.danger)
        assertFalse(run(HomeStatus.CONNECTED, HomeStatus.UNREACHABLE).first.danger)
    }
}
