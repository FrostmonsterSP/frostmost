package pro.depworks.frostmost.core

import android.content.Context
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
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
}
