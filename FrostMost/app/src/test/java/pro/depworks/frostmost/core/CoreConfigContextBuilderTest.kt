package pro.depworks.frostmost.core

import android.content.Context
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

class CoreConfigContextBuilderTest : MmkvStorageTestCase() {
    @Test
    fun usesResolvedMainProfileWithoutReadingItAgain() {
        val context = mock<Context>()
        val guid = "selected"
        val profile = ProfileItem.create(EConfigType.CUSTOM)

        val result = checkNotNull(CoreConfigContextBuilder.build(context, guid, profile))

        assertEquals(guid, result.guid)
        assertTrue(result.isCustom)
        assertNull(CoreConfigContextBuilder.build(context, guid))
    }

    @Test
    fun invalidPolicyGroupFilterMatchesRemarksAsText() {
        val context = mock<Context>()
        listOf("literal" to "a[b", "other" to "Alpha").forEach { (guid, remarks) ->
            MmkvManager.encodeServerConfig(guid, ProfileItem.create(EConfigType.VLESS).apply {
                this.remarks = remarks
                server = "203.0.113.1"
                serverPort = "443"
            })
        }
        MmkvManager.encodeServerList(mutableListOf("literal", "other"), AppConfig.DEFAULT_SUBSCRIPTION_ID)
        val policy = ProfileItem.create(EConfigType.POLICYGROUP).apply {
            remarks = "policy"
            policyGroupFilter = "["
        }

        val result = checkNotNull(CoreConfigContextBuilder.build(context, "policy", policy))

        val proxy = result.resolvedOutbounds.first { it.tag == AppConfig.TAG_PROXY }
        assertEquals(listOf("a[b"), proxy.resolvedProfiles.map { it.remarks })
    }
}
