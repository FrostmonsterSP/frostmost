package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.util.JsonUtil

/** An update gives every server a new GUID. The server picked in a subscription is followed, whether it is in use or not. */
class RememberedServerReplacementTest : MmkvStorageTestCase() {
    private fun server(name: String) = ProfileItem.create(EConfigType.TROJAN).apply {
        remarks = name
        server = "$name.test"
        serverPort = "443"
        password = "secret"
        subscriptionId = SUB
    }

    @BeforeEach
    fun twoSubscriptions() {
        val old = listOf("one", "two", "three")
        mainValues["SUB_IDS"] = JsonUtil.toJson(listOf("other", SUB))
        mainValues["SUB_SERVERS_other"] = """["in-use"]"""
        mainValues["SUB_SERVERS_$SUB"] = JsonUtil.toJson(old.map { "old-$it" })
        profileValues["in-use"] = JsonUtil.toJson(server("elsewhere").apply { subscriptionId = "other" })
        old.forEach { profileValues["old-$it"] = JsonUtil.toJson(server(it)) }
    }

    private fun remember(guid: String?) {
        subValues[SUB] = JsonUtil.toJson(SubscriptionItem(remarks = "Mine", url = "https://x.test", selectedGuid = guid))
    }

    /** The list is stored from the last to the first, so "one" is shown first again. */
    private fun update(vararg names: String = arrayOf("three", "two", "one")) =
        MmkvManager.saveServerProfiles(names.associate { "new-$it" to server(it) }, emptyMap(), SUB, append = false)

    private fun remembered() = checkNotNull(SubscriptionStore.decodeSubscription(SUB)).selectedGuid

    @Test
    fun aSubscriptionThatIsNotInUseKeepsItsServer() {
        mainValues["SELECTED_SERVER"] = "in-use"
        remember("old-three")

        update()

        assertEquals("new-three", remembered())
        assertEquals("in-use", MmkvManager.getSelectServer())
    }

    @Test
    fun theSubscriptionInUseKeepsItsServerToo() {
        mainValues["SELECTED_SERVER"] = "old-two"
        remember("old-two")

        update()

        assertEquals("new-two", remembered())
        assertEquals("new-two", MmkvManager.getSelectServer())
    }

    @Test
    fun theRestOfTheSubscriptionIsNotTouched() {
        mainValues["SELECTED_SERVER"] = "in-use"
        remember("old-three")

        update()

        val item = checkNotNull(SubscriptionStore.decodeSubscription(SUB))
        assertEquals("Mine" to "https://x.test", item.remarks to item.url)
    }

    @Test
    fun nothingIsRememberedWhenNothingWasPicked() {
        mainValues["SELECTED_SERVER"] = "in-use"
        remember(null)

        update()

        assertNull(remembered())
    }

    @Test
    fun aServerAddedToTheListDoesNotChangeTheChoice() {
        mainValues["SELECTED_SERVER"] = "in-use"
        remember("old-three")

        MmkvManager.saveServerProfiles(mapOf("added" to server("four")), emptyMap(), SUB, append = true)

        assertEquals("old-three", remembered())
    }

    private companion object {
        const val SUB = "mine"
    }
}
