package pro.depworks.frostmost.ui

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.content.Intent
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.CoreNativeManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.NavigationBarsSpacer
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.VersionInfoBlock
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.util.Utils

class AboutActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::AboutSection)
}

internal class AboutSection(environment: SectionEnvironment) : SectionController(environment) {
    @Composable
    override fun ScreenContent() {
        AboutScreen(
            onBackClick = { finish() },
            onTranslatorsClick = {
                startActivity(Intent(this, TranslatorsActivity::class.java))
            }
        )
    }
}

@Composable
fun AboutScreen(
    onBackClick: () -> Unit,
    onTranslatorsClick: () -> Unit
) {
    val context = LocalContext.current
    var showOssDialog by remember { mutableStateOf(false) }

    val libVersion = remember { CoreNativeManager.getLibVersion() }
    val versionText = "v${BuildConfig.VERSION_NAME} ($libVersion)"
    val appIdText = BuildConfig.APPLICATION_ID

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_about),
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    top = FrostSpacing.s,
                    bottom = innerPadding.calculateBottomPadding() + FrostSpacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap),
        ) {
            FrostListGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_source_code_24dp),
                    title = stringResource(R.string.title_source_code),
                    onClick = { Utils.openUri(context, AppConfig.APP_URL) }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.license_24px),
                    title = stringResource(R.string.title_oss_license),
                    onClick = { showOssDialog = true }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_translate_24dp),
                    title = stringResource(R.string.title_translators),
                    onClick = onTranslatorsClick
                )
            }
            FrostListGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_feedback_24dp),
                    title = stringResource(R.string.title_pref_feedback),
                    onClick = { Utils.openUri(context, AppConfig.APP_ISSUES_URL) }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_privacy_24dp),
                    title = stringResource(R.string.title_privacy_policy),
                    onClick = { Utils.openUri(context, AppConfig.APP_PRIVACY_POLICY) }
                )
            }
            FrostCardGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = FrostSpacing.l,
                        vertical = FrostSpacing.m,
                    ),
                    verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
                ) {
                    // States plainly what this build is. Without it the screen names a version and
                    // a repository that look like upstream's, which misleads the user about
                    // who made the build and where its bugs belong.
                    Text(
                        text = stringResource(R.string.about_fork_notice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            VersionInfoBlock(
                versionText = versionText,
                appIdText = appIdText
            )
            NavigationBarsSpacer()
        }
    }

    if (showOssDialog) {
        FrostModal(title = stringResource(R.string.title_oss_license), onDismiss = { showOssDialog = false }) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        loadUrl("file:///android_asset/open_source_licenses.html")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 300.dp)
            )
        }
    }
}
