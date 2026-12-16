package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

/**
 * Assertions for the deterministic alert decision of [SubscriptionUsageAlerts].
 *
 * Only the pure functions are exercised, so the suite needs no MMKV handles and extends nothing:
 * adding an MMKV-owning base class here would be a second stubbing of the shared static handles.
 */
class SubscriptionUsageAlertsTest {

    /** A fixed "now" so expiry arithmetic is exact; the value itself carries no meaning. */
    private val now = 1_800_000_000_000L

    private fun infoIn(days: Long, used: Long, total: Long) = SubscriptionUsageInfo(
        upload = used,
        download = 0,
        total = total,
        expire = TimeUnit.MILLISECONDS.toSeconds(now + TimeUnit.DAYS.toMillis(days)),
    )

    private fun assertNoAlert(info: SubscriptionUsageInfo, message: String) {
        assertEquals(emptySet<SubscriptionUsageAlertKind>(), SubscriptionUsageAlerts.evaluate(info, now), message)
    }

    // ---- no limit / no expiry produce nothing ------------------------------------------------

    @Test
    fun `unlimited traffic never alerts`() {
        assertNoAlert(
            infoIn(days = 30, used = Long.MAX_VALUE / 2, total = 0),
            "total == 0 means unlimited",
        )
    }

    @Test
    fun `no expiry date never alerts`() {
        assertNoAlert(
            SubscriptionUsageInfo(upload = 0, download = 0, total = 100, expire = 0),
            "expire == 0 means never expires",
        )
    }

    // ---- traffic thresholds ------------------------------------------------------------------

    @Test
    fun `just below the threshold stays silent`() {
        assertNoAlert(
            infoIn(days = 30, used = 89, total = 100),
            "0.89 is under the 0.90 card threshold",
        )
    }

    @Test
    fun `at the threshold raises the traffic alert`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 30, used = 90, total = 100), now),
        )
    }

    @Test
    fun `used up raises the depleted alert instead of the warning`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 30, used = 100, total = 100), now),
        )
    }

    @Test
    fun `over quota is still depleted`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 30, used = 150, total = 100), now),
        )
    }

    // ---- expiry thresholds -------------------------------------------------------------------

    @Test
    fun `four days left stays silent`() {
        assertNoAlert(infoIn(days = 4, used = 0, total = 100), "outside the 3 day window")
    }

    @Test
    fun `three days left raises the expiry alert`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.EXPIRY_SOON),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 3, used = 0, total = 100), now),
        )
    }

    @Test
    fun `two days left raises the expiry alert`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.EXPIRY_SOON),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 2, used = 0, total = 100), now),
        )
    }

    @Test
    fun `past expiry raises the expired alert`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.EXPIRED),
            SubscriptionUsageAlerts.evaluate(infoIn(days = -1, used = 0, total = 100), now),
        )
    }

    @Test
    fun `expiry exactly now counts as expired`() {
        assertEquals(
            setOf(SubscriptionUsageAlertKind.EXPIRED),
            SubscriptionUsageAlerts.evaluate(infoIn(days = 0, used = 0, total = 100), now),
        )
    }

    // ---- state mapping -----------------------------------------------------------------------

    @Test
    fun `both expiry kinds collapse into one flag`() {
        assertEquals(
            SubscriptionUsageAlertState(expiryAlert = true),
            SubscriptionUsageAlerts.toState(setOf(SubscriptionUsageAlertKind.EXPIRY_SOON)),
        )
        assertEquals(
            SubscriptionUsageAlertState(expiryAlert = true),
            SubscriptionUsageAlerts.toState(setOf(SubscriptionUsageAlertKind.EXPIRED)),
        )
    }

    // ---- dedupe and escalation ---------------------------------------------------------------

    @Test
    fun `a flag already up is not reported again`() {
        val previous = SubscriptionUsageAlertState(trafficAlert = true)
        val next = SubscriptionUsageAlerts.toState(setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT))
        assertEquals(
            emptySet<SubscriptionUsageAlertKind>(),
            SubscriptionUsageAlerts.newKinds(previous, next, setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT)),
            "a repeated automatic refresh must not re-notify",
        )
    }

    @Test
    fun `depleted is reported when it rises from the warning only`() {
        val previous = SubscriptionUsageAlertState(trafficAlert = true)
        val currentKinds = setOf(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED)
        val next = SubscriptionUsageAlerts.toState(currentKinds)
        assertEquals(
            setOf(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED),
            SubscriptionUsageAlerts.newKinds(previous, next, currentKinds),
        )
    }

    @Test
    fun `expiry escalation to expired is reported as expired`() {
        val previous = SubscriptionUsageAlertState(expiryAlert = true)
        val currentKinds = setOf(SubscriptionUsageAlertKind.EXPIRED)
        val next = SubscriptionUsageAlerts.toState(currentKinds)
        assertEquals(
            emptySet<SubscriptionUsageAlertKind>(),
            SubscriptionUsageAlerts.newKinds(previous, next, currentKinds),
            "the expiry flag is a single flag; it does not rise again",
        )
    }

    @Test
    fun `nothing rises from an empty previous state to an empty state`() {
        assertTrue(
            SubscriptionUsageAlerts.newKinds(
                SubscriptionUsageAlertState(),
                SubscriptionUsageAlertState(),
                emptySet(),
            ).isEmpty(),
        )
    }

    // ---- the two switches in the update dialog gate the alerts ---------------------------------

    @Test
    fun `both switches off silence every kind`() {
        val all = SubscriptionUsageAlertKind.entries.toSet()
        assertTrue(
            SubscriptionUsageAlerts.filterEnabled(all, trafficEnabled = false, expiryEnabled = false).isEmpty(),
            "both switches default to off, so nothing may notify until the user opts in",
        )
    }

    @Test
    fun `traffic switch gates only the traffic kinds`() {
        val all = SubscriptionUsageAlertKind.entries.toSet()
        assertEquals(
            setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT, SubscriptionUsageAlertKind.TRAFFIC_DEPLETED),
            SubscriptionUsageAlerts.filterEnabled(all, trafficEnabled = true, expiryEnabled = false),
        )
    }

    @Test
    fun `expiry switch gates only the expiry kinds`() {
        val all = SubscriptionUsageAlertKind.entries.toSet()
        assertEquals(
            setOf(SubscriptionUsageAlertKind.EXPIRY_SOON, SubscriptionUsageAlertKind.EXPIRED),
            SubscriptionUsageAlerts.filterEnabled(all, trafficEnabled = false, expiryEnabled = true),
        )
    }

    @Test
    fun `both switches on keep every kind`() {
        val all = SubscriptionUsageAlertKind.entries.toSet()
        assertEquals(all, SubscriptionUsageAlerts.filterEnabled(all, trafficEnabled = true, expiryEnabled = true))
    }

    @Test
    fun `switching off a kind lowers its flag so turning it back on notifies again`() {
        // Traffic alert is on and already shown.
        val shown = SubscriptionUsageAlerts.toState(
            SubscriptionUsageAlerts.filterEnabled(
                setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT), trafficEnabled = true, expiryEnabled = false,
            )
        )
        assertTrue(shown.trafficAlert, "the alert was recorded while the switch was on")

        // User turns the switch off: the kind is filtered out, so the flag drops.
        val quiet = SubscriptionUsageAlerts.toState(
            SubscriptionUsageAlerts.filterEnabled(
                setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT), trafficEnabled = false, expiryEnabled = false,
            )
        )
        assertTrue(!quiet.trafficAlert, "a switched-off alert must not stay recorded as shown")

        // Turning it back on reports it once more rather than staying silent for ever.
        val currentKinds = setOf(SubscriptionUsageAlertKind.TRAFFIC_ALERT)
        assertEquals(
            currentKinds,
            SubscriptionUsageAlerts.newKinds(quiet, shown, currentKinds),
        )
    }
}
