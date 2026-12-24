package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SubscriptionGroupNameTest {
    @Test
    fun untouchedDefaultGroupShowsTheLocalizedName() =
        assertEquals("Manual", subscriptionDisplayName(DEFAULT_SUBSCRIPTION_ID, "Default", "Manual"))

    @Test
    fun nameTheUserGaveIsShownAndStoredAsIs() {
        assertEquals("Home", subscriptionDisplayName(DEFAULT_SUBSCRIPTION_ID, "Home", "Manual"))
        assertEquals("Home", subscriptionStoredName(DEFAULT_SUBSCRIPTION_ID, "Home", "Manual"))
    }

    @Test
    fun anotherGroupMayBeCalledDefaultOrManual() {
        assertEquals("Default", subscriptionDisplayName("other", "Default", "Manual"))
        assertEquals("Manual", subscriptionStoredName("other", "Manual", "Manual"))
    }

    @Test
    fun savingTheUntouchedNameKeepsTheStoredOne() =
        assertEquals("Default", subscriptionStoredName(DEFAULT_SUBSCRIPTION_ID, "Manual", "Manual"))
}
