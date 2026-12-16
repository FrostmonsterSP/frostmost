package pro.depworks.frostmost.ui.userasset

import android.app.Application
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.AssetUrlCache
import pro.depworks.frostmost.dto.entities.AssetUrlItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock

class UserAssetViewModelTest {
    private val viewModel = UserAssetViewModel(mock(Application::class.java))

    @Test
    fun builtInIdentitySurvivesReloadAndSourceChange() {
        val first = viewModel.buildAssetList(null, "first/source")
        val reloaded = viewModel.buildAssetList(emptyList(), "second/source")

        assertEquals(3, first.size)
        assertEquals(first.size, first.map { it.guid }.distinct().size)
        assertEquals(first.map { it.guid }, reloaded.map { it.guid })
        assertTrue(reloaded.all { it.assetUrl.locked == true })
        assertEquals(
            AppConfig.GEOIP_ONLY_CN_PRIVATE_URL,
            reloaded.single { it.assetUrl.remarks == AppConfig.GEOIP_ONLY_CN_PRIVATE_DAT }.assetUrl.url,
        )
    }

    @Test
    fun defaultSourceIsRunetfreedomAndBuildsItsReleaseUrls() {
        val defaultSource = AppConfig.GEO_FILES_SOURCES.first()
        assertEquals("runetfreedom/russia-v2ray-rules-dat", defaultSource)

        val rows = viewModel.buildAssetList(null, defaultSource)

        listOf(AppConfig.GEOSITE_DAT, AppConfig.GEOIP_DAT).forEach { fileName ->
            assertEquals(
                "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/$fileName",
                rows.single { it.assetUrl.remarks == fileName }.assetUrl.url,
            )
        }
        assertEquals(
            AppConfig.GEOIP_ONLY_CN_PRIVATE_URL,
            rows.single { it.assetUrl.remarks == AppConfig.GEOIP_ONLY_CN_PRIVATE_DAT }.assetUrl.url,
        )
    }

    @Test
    fun savedAssetKeepsItsIdentityAndReplacesMatchingBuiltIn() {
        val saved = AssetUrlCache("saved-guid", AssetUrlItem(AppConfig.GEOSITE_DAT, "https://example.invalid/geosite.dat"))
        val custom = AssetUrlCache("custom-guid", AssetUrlItem("custom.dat", "file"))
        val builtIns = viewModel.buildAssetList(emptyList(), "source")
        val rows = viewModel.buildAssetList(listOf(saved, custom), "source")

        assertEquals(4, rows.size)
        assertEquals(saved, rows.single { it.assetUrl.remarks == saved.assetUrl.remarks })
        assertEquals(custom, rows.single { it.guid == custom.guid })
        assertEquals(
            builtIns.filter { it.assetUrl.remarks != AppConfig.GEOSITE_DAT }.map { it.guid },
            rows.filter { it.assetUrl.locked == true }.map { it.guid },
        )
    }
}
