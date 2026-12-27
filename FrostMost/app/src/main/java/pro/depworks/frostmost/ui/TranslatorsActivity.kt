package pro.depworks.frostmost.ui

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.TranslatorsCredit
import pro.depworks.frostmost.dto.TranslatorsParser
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostListItem
import pro.depworks.frostmost.ui.compose.FrostSectionTitle
import pro.depworks.frostmost.ui.compose.FrostSpacing
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import pro.depworks.frostmost.ui.compose.NavigationBarsSpacer
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.util.Utils

class TranslatorsActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::TranslatorsSection)
}

internal class TranslatorsSection(environment: SectionEnvironment) : SectionController(environment) {
    @Composable
    override fun ScreenContent() {
        TranslatorsScreen(onBackClick = { finish() })
    }
}

@Composable
fun TranslatorsScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val credits = remember {
        TranslatorsParser.parse(Utils.readTextFromAssets(context, "translators.json"))
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_translators),
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = FrostSpacing.screenH,
                end = FrostSpacing.screenH,
                top = FrostSpacing.s,
                bottom = innerPadding.calculateBottomPadding() + FrostSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap)
        ) {
            items(credits, key = { it.language }) { credit ->
                TranslationCreditCard(credit)
            }
            item {
                NavigationBarsSpacer()
            }
        }
    }
}

@Composable
private fun TranslationCreditCard(credit: TranslatorsCredit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        FrostSectionTitle(credit.language)
        FrostListGroup {
            credit.contributors.forEach { contributor ->
                val name = contributor.displayName ?: contributor.name
                val openLabel = stringResource(R.string.acc_open_profile, name)
                val link = contributor.url
                // Only a contributor with a link is a control. The glyph beside the name is decorative.
                FrostListItem(
                    title = name,
                    onClick = link?.let { { Utils.openUri(context, it) } },
                    modifier = if (link != null) Modifier.semantics { onClick(label = openLabel, action = null) } else Modifier,
                    icon = if (link != null) painterResource(R.drawable.ic_github_24dp) else null,
                )
            }
        }
    }
}
