package pro.depworks.frostmost.ui.settings

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.ui.compose.SettingsEditItem
import pro.depworks.frostmost.ui.compose.SettingsListItem
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem

/** One row of the settings screen: what the search reads and what is drawn. */
internal class SettingsRow(
    @param:StringRes val title: Int,
    @param:StringRes val summary: Int?,
    val content: @Composable () -> Unit,
)

internal class SettingsSectionRows(@param:StringRes val title: Int, val rows: List<SettingsRow>) {
    /** The section with the rows that match [query], null when none does. */
    fun matching(query: String, text: (Int) -> String): SettingsSectionRows? = rows
        .filter { settingMatches(query, text(it.title), it.summary?.let(text)) }
        .takeIf { it.isNotEmpty() }
        ?.let { SettingsSectionRows(title, it) }
}

/** Every word of [query] stands somewhere in the title or in the explanation, in any order. */
internal fun settingMatches(query: String, title: String, summary: String?): Boolean =
    query.split(' ').filter { it.isNotBlank() }.all { word ->
        title.contains(word, ignoreCase = true) || summary?.contains(word, ignoreCase = true) == true
    }

internal fun settingsSection(@StringRes title: Int, rows: SettingsRowsBuilder.() -> Unit) =
    SettingsSectionRows(title, SettingsRowsBuilder().apply(rows).rows)

/** Lists the rows without composing them, so a search can leave some out. */
internal class SettingsRowsBuilder {
    val rows = mutableListOf<SettingsRow>()

    fun row(@StringRes title: Int, @StringRes summary: Int? = null, content: @Composable () -> Unit) {
        rows += SettingsRow(title, summary, content)
    }

    fun switch(
        @StringRes title: Int,
        @StringRes summary: Int? = null,
        checked: Boolean,
        enabled: Boolean = true,
        onCheckedChange: (Boolean) -> Unit,
    ) = row(title, summary) {
        SettingsSwitchItem(
            title = stringResource(title),
            summary = summary?.let { stringResource(it) },
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }

    fun edit(
        @StringRes title: Int,
        value: String,
        enabled: Boolean = true,
        isPassword: Boolean = false,
        keyboardNumber: Boolean = false,
        onValueChanged: (String) -> Unit,
    ) = row(title) {
        SettingsEditItem(
            title = stringResource(title),
            value = value,
            enabled = enabled,
            isPassword = isPassword,
            keyboardNumber = keyboardNumber,
            onValueChanged = onValueChanged,
        )
    }

    fun list(
        @StringRes title: Int,
        @ArrayRes entries: Int,
        @ArrayRes values: Int,
        selectedValue: String,
        enabled: Boolean = true,
        onSelected: (String) -> Unit,
    ) = row(title) {
        SettingsListItem(
            title = stringResource(title),
            entries = stringArrayResource(entries).toList(),
            values = stringArrayResource(values).toList(),
            selectedValue = selectedValue,
            enabled = enabled,
            onSelected = onSelected,
        )
    }

    fun menu(@StringRes title: Int, @StringRes subtitle: Int? = null, onClick: () -> Unit) = row(title, subtitle) {
        SettingsMenuItem(
            title = stringResource(title),
            subtitle = subtitle?.let { stringResource(it) },
            onClick = onClick,
        )
    }
}
