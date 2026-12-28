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
import pro.depworks.frostmost.ui.compose.FrostFieldAction
import pro.depworks.frostmost.ui.compose.FrostListGroup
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

/** Where a list is updated from, and whether an automatic update may replace it. */
data class HomeListSource(val url: String = "", val isProtected: Boolean = false) {
    /** Whether [text] in the field of the address is not saved yet. */
    fun isChangedBy(text: String): Boolean = text.trim() != url
}

/** The two lists a group can get from an address. */
enum class HomeList { RULES, APPS }

/** What the user asked for in the window of [list], an address to keep or an update; [result] is null while it is loading. */
data class HomeListUpdate(val groupId: String, val list: HomeList, val result: HomeListResult?)

enum class HomeListResult(val messageRes: Int, val isError: Boolean) {
    APPLIED(R.string.home_list_applied, false),
    UNCHANGED(R.string.home_list_unchanged, false),
    /** The address was stored; the list was not loaded. */
    SAVED(R.string.home_list_saved, false),
    /** The address was erased, so the provider's one is accepted again. */
    CLEARED(R.string.home_list_cleared, false),
    BAD_ADDRESS(R.string.home_list_bad_address, true),
    UNAVAILABLE(R.string.home_list_unavailable, true),
    REJECTED(R.string.home_list_rejected, true),
}

/**
 * Three things that do not depend on each other: the address of a list, its update right now, and its protection from
 * automatic updates. The button on the line of the address saves a changed one and otherwise loads the list from it.
 */
@Composable
internal fun HomeListSourceFields(
    label: String,
    source: HomeListSource,
    url: String,
    onUrlChange: (String) -> Unit,
    /** The last update of this very list, null when there was none since the window opened. */
    update: HomeListUpdate?,
    onSave: () -> Unit,
    onUpdate: () -> Unit,
    onProtect: (Boolean) -> Unit,
) {
    val loading = update != null && update.result == null
    val isChanged = source.isChangedBy(url)
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        FrostTextField(
            value = url,
            onValueChange = onUrlChange,
            label = label,
            placeholder = "https://",
            isError = update?.result?.isError == true,
            supportingText = update?.let { stringResource(it.result?.messageRes ?: R.string.home_list_loading) },
            singleLine = true,
            action = if (isChanged) {
                FrostFieldAction(stringResource(R.string.acc_save), R.drawable.ic_save_24dp, onClick = onSave)
            } else {
                FrostFieldAction(
                    stringResource(R.string.home_list_update),
                    R.drawable.ic_refresh_24dp,
                    enabled = source.url.isNotEmpty() && !loading,
                    onClick = onUpdate,
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (isChanged) onSave() else defaultKeyboardAction(ImeAction.Done) }),
        )
        FrostListGroup {
            SettingsSwitchItem(
                title = stringResource(R.string.home_list_protect),
                summary = stringResource(R.string.home_list_protect_note),
                checked = source.isProtected,
                onCheckedChange = onProtect,
            )
        }
    }
}
