package pro.depworks.frostmost.ui.subscription

import androidx.compose.foundation.layout.Arrangement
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
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostFormSection

/**
 * What few subscriptions need, folded into one row: the filter of the servers, what the request of an update carries, and
 * the entry and exit proxies of the chain. "Manual" ([isManual]) downloads nothing, so it has the chain alone.
 */
@Composable
internal fun SubscriptionAdvancedSection(
    filter: String,
    userAgent: String,
    requestHeaders: String,
    prevProfile: String,
    nextProfile: String,
    profileSuggestions: List<String>,
    onFilterChange: (String) -> Unit,
    onUserAgentChange: (String) -> Unit,
    onRequestHeadersChange: (String) -> Unit,
    onPrevProfileChange: (String) -> Unit,
    onNextProfileChange: (String) -> Unit,
    isManual: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap)) {
        CollapsiblePreferenceGroupHeader(
            title = stringResource(R.string.sub_section_advanced),
            expanded = expanded,
            onExpandedChange = { expanded = it },
        )
        if (expanded) {
            if (!isManual) {
                FrostFormSection(title = stringResource(R.string.sub_section_download)) {
                    FormTextField(stringResource(R.string.sub_setting_filter), filter, onFilterChange)
                    FormTextField(stringResource(R.string.sub_setting_user_agent), userAgent, onUserAgentChange)
                    FormTextField(stringResource(R.string.sub_setting_request_headers), requestHeaders, onRequestHeadersChange)
                }
            }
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
