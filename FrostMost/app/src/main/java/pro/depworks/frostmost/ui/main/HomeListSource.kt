package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import pro.depworks.frostmost.R
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextField
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem

/** What "Rules" and "Apps" say about one group. A null [preset] means rules of the user's own. */
data class HomeGroupSettings(
    val preset: RoutingType? = null,
    val apps: HomeApps = HomeApps.All,
    val rulesSource: HomeListSource = HomeListSource(),
    val appsSource: HomeListSource = HomeListSource(),
)

/** Where a list is updated from, and whether an update may replace it. */
data class HomeListSource(val url: String = "", val isProtected: Boolean = false)

/** The two lists a group can get from an address. */
enum class HomeList { RULES, APPS }

/** An update the user asked for in the window of [list]; [result] is null while it is loading. */
data class HomeListUpdate(val groupId: String, val list: HomeList, val result: HomeListResult?)

enum class HomeListResult(val messageRes: Int, val isError: Boolean) {
    APPLIED(R.string.home_list_applied, false),
    UNCHANGED(R.string.home_list_unchanged, false),
    /** The address was erased, so the provider's one is accepted again. */
    CLEARED(R.string.home_list_cleared, false),
    BAD_ADDRESS(R.string.home_list_bad_address, true),
    UNAVAILABLE(R.string.home_list_unavailable, true),
    REJECTED(R.string.home_list_rejected, true),
}

/**
 * The address of a list, the button that loads it and the protection from updates. A protected list has nothing to load,
 * so the button waits until the protection is off.
 */
@Composable
internal fun HomeListSourceFields(
    label: String,
    url: String,
    onUrlChange: (String) -> Unit,
    isProtected: Boolean,
    /** The last update of this very list, null when there was none since the window opened. */
    update: HomeListUpdate?,
    onUpdate: () -> Unit,
    onProtect: (Boolean) -> Unit,
) {
    val loading = update != null && update.result == null
    val canUpdate = !isProtected && !loading
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        FrostTextField(
            value = url,
            onValueChange = onUrlChange,
            label = label,
            placeholder = "https://",
            isError = update?.result?.isError == true,
            supportingText = update?.let { stringResource(it.result?.messageRes ?: R.string.home_list_loading) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canUpdate) onUpdate() }),
        )
        FrostSecondaryButton(
            label = stringResource(R.string.home_list_update),
            onClick = onUpdate,
            enabled = canUpdate,
        )
        FrostListGroup {
            SettingsSwitchItem(
                title = stringResource(R.string.home_list_protect),
                summary = stringResource(R.string.home_list_protect_note),
                checked = isProtected,
                onCheckedChange = onProtect,
            )
        }
    }
}
