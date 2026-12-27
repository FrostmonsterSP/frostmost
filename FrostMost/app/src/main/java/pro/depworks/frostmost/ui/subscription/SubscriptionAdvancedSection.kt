package pro.depworks.frostmost.ui.subscription

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.CollapsiblePreferenceGroupHeader
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FrostFormSection

/** What few subscriptions need, folded into one row: the entry and exit proxies of the chain. */
@Composable
internal fun SubscriptionAdvancedSection(
    prevProfile: String,
    nextProfile: String,
    profileSuggestions: List<String>,
    onPrevProfileChange: (String) -> Unit,
    onNextProfileChange: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        CollapsiblePreferenceGroupHeader(
            title = stringResource(R.string.sub_section_advanced),
            expanded = expanded,
            onExpandedChange = { expanded = it },
        )
        if (expanded) {
            FrostFormSection(title = stringResource(R.string.server_title_proxy_chain)) {
                FormDropdownField(
                    label = stringResource(R.string.sub_setting_pre_profile),
                    placeholder = stringResource(R.string.sub_setting_pre_profile_tip),
                    value = prevProfile,
                    options = profileSuggestions,
                    onValueChange = onPrevProfileChange,
                    editable = true,
                    supportingText = stringResource(R.string.sub_setting_entry_proxy_tip)
                )
                FormDropdownField(
                    label = stringResource(R.string.sub_setting_next_profile),
                    placeholder = stringResource(R.string.sub_setting_pre_profile_tip),
                    value = nextProfile,
                    options = profileSuggestions,
                    onValueChange = onNextProfileChange,
                    editable = true,
                    supportingText = stringResource(R.string.sub_setting_exit_proxy_tip)
                )
            }
        }
    }
}
