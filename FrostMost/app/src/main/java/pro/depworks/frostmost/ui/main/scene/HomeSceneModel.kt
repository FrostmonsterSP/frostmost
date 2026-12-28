package pro.depworks.frostmost.ui.main.scene

import pro.depworks.frostmost.ui.main.HomeStatus
import kotlin.math.PI
import kotlin.math.sin

/** The pictures of the home screen; [stored] is the value kept in the settings and sent by a provider. */
internal enum class HomeSceneKind(val stored: String) {
    BRIDGE("bridge"),
    ARCHES("arches"),
    AURORA("aurora"),
    CRYSTAL("crystal");

    companion object {
        fun from(stored: String?): HomeSceneKind? = entries.firstOrNull { it.stored == stored }
    }
}

/** The stored choice that follows the provider and, without one, the default picture. */
internal const val HOME_SCENE_AUTO = "auto"

/** The stored choice of a page without a picture: the logo alone stands in its place. */
internal const val HOME_SCENE_NONE = "none"

/**
 * The picture to draw, or null for the logo alone: the user's own choice, then the [provider]'s, then the bridge.
 * An unknown [stored] value counts as "no choice", so a value of a newer version never hides the picture.
 */
internal fun resolveScene(stored: String?, provider: HomeSceneKind? = null): HomeSceneKind? =
    if (stored == HOME_SCENE_NONE) null
    else HomeSceneKind.from(stored) ?: provider ?: HomeSceneKind.BRIDGE

/**
 * What a picture shows, apart from its motion. Every picture draws the same numbers, so a new one needs no
 * knowledge of the connection.
 */
internal data class SceneTarget(
    /** How much of the link is built, 0..1; only a server that answered closes it. */
    val link: Float,
    /** The page is filled with the accent of the subscription. */
    val lit: Boolean = false,
    /** The mark of a break is shown. */
    val error: Boolean = false,
    /** The break is a failure and not a server that is only silent. */
    val danger: Boolean = false,
    /** Something is being waited for. */
    val busy: Boolean = false,
)

internal fun sceneTarget(status: HomeStatus): SceneTarget = when (status) {
    HomeStatus.DISCONNECTED, HomeStatus.NEEDS_PERMISSION -> SceneTarget(link = 0f)
    HomeStatus.CONNECTING, HomeStatus.RECOVERING, HomeStatus.SWITCHING -> SceneTarget(link = 0.56f, busy = true)
    HomeStatus.CHECKING -> SceneTarget(link = 0.84f, busy = true)
    HomeStatus.CONNECTED -> SceneTarget(link = 1f, lit = true)
    HomeStatus.UNREACHABLE -> SceneTarget(link = 0.80f, error = true)
    HomeStatus.FAILED, HomeStatus.LOST -> SceneTarget(link = 0.10f, error = true, danger = true)
}

/** The full height of a picture in its own units. */
internal const val SCENE_UNITS = 250f

/** The heights, in dp, between which a picture goes from its lowest form to its full one. */
private const val LOW_HEIGHT = 48f
private const val FULL_HEIGHT = 200f

/**
 * How many units of a picture are visible in [heightDp]. A low place shows less sky instead of a smaller
 * picture: the thing that tells the state must stay readable there.
 */
internal fun sceneVisibleUnits(kind: HomeSceneKind?, heightDp: Float): Float {
    val lowest = when (kind) {
        HomeSceneKind.BRIDGE -> 112f
        HomeSceneKind.ARCHES, HomeSceneKind.AURORA -> 200f
        HomeSceneKind.CRYSTAL -> 225f
        null -> 170f
    }
    val t = ((heightDp - LOW_HEIGHT) / (FULL_HEIGHT - LOW_HEIGHT)).coerceIn(0f, 1f)
    return lowest + (SCENE_UNITS - lowest) * t
}

/** The numbers of one frame. Written by the driver in [HomeScene] and read while drawing. */
internal class SceneFrame {
    var link = 0f
    var lit = 0f
    var error = 0f
    var busy = 0f
    /** One pass of light after the connection is up, 0..1. */
    var spark = 0f
    var danger = false
    /** Seconds since the wait began. */
    var time = 0f
    /** The slow light of the logo, 0..1; it goes on in every state, so [snapTo] leaves it alone. */
    var breath = 0.5f
    /** Degrees a picture with sixfold symmetry has turned by, 0..60. */
    var turn = 0f

    fun snapTo(target: SceneTarget) {
        link = target.link
        lit = if (target.lit) 1f else 0f
        error = if (target.error) 1f else 0f
        busy = 0f
        spark = 0f
        danger = target.danger
        time = 0f
        turn = 0f
    }
}

/** Milliseconds a picture takes to reach the state; the wait at a start is the longest. */
internal fun sceneDurationMillis(status: HomeStatus): Int = when (status) {
    HomeStatus.CONNECTING -> 1_500
    HomeStatus.CONNECTED -> 620
    else -> 560
}

/** When the pass of light begins and how long it lasts. */
internal const val SPARK_DELAY_MS = 560
internal const val SPARK_MS = 1_300

/**
 * Moves a frame from where it stood when a state came to [target]. [elapsed] is in milliseconds.
 * Returns whether another frame is needed: at rest nothing is drawn again.
 */
internal class SceneMotion(private val status: HomeStatus, private val frame: SceneFrame) {
    private val target = sceneTarget(status)
    private val link = frame.link
    private val lit = frame.lit
    private val error = frame.error
    private val busy = frame.busy
    private val turn = frame.turn
    private val duration = sceneDurationMillis(status)

    init {
        if (target.error) frame.danger = target.danger
    }

    fun advance(elapsed: Float): Boolean {
        val q = easeInOutCubic((elapsed / duration).coerceIn(0f, 1f))
        frame.link = mix(link, target.link, q)
        frame.error = mix(error, if (target.error) 1f else 0f, q)
        frame.busy = mix(busy, if (target.busy) 1f else 0f, q)
        frame.lit = mix(lit, if (target.lit) 1f else 0f, ((elapsed - LIT_DELAY_MS) / LIT_MS).coerceIn(0f, 1f))
        frame.time = elapsed / 1_000f
        frame.turn = if (target.busy) (turn + elapsed * TURN_PER_MS) % 60f else mix(turn, if (turn > 30f) 60f else 0f, q)
        frame.spark = if (target.lit) ((elapsed - SPARK_DELAY_MS) / SPARK_MS).coerceIn(0f, 1f) else 0f
        val lasts = if (target.lit) SPARK_DELAY_MS + SPARK_MS else duration
        val moving = target.busy || elapsed < lasts
        if (!moving) frame.snapTo(target)
        return moving
    }

    private companion object {
        const val LIT_DELAY_MS = 140
        const val LIT_MS = 320
        const val TURN_PER_MS = 0.0132f
    }
}

/** One breath of the logo's light, in milliseconds. */
private const val BREATH_MS = 4_200f

/** The light of the logo [elapsed] milliseconds after it came, from the half it stands still at. */
internal fun sceneBreath(elapsed: Float): Float = 0.5f + 0.5f * sin(elapsed / BREATH_MS * 2 * PI.toFloat())

internal fun mix(from: Float, to: Float, t: Float): Float = from + (to - from) * t

internal fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4 * t * t * t else 1 - (2 - 2 * t).let { it * it * it } / 2

internal fun easeOutCubic(t: Float): Float = 1 - (1 - t).let { it * it * it }
