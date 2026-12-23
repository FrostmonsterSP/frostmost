package pro.depworks.frostmost.ui.server

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FormTextField

class ServerShadowsocksActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::ServerShadowsocksSection)
}

internal class ServerShadowsocksSection(environment: SectionEnvironment) : BaseServerSection(environment) {
    override val serverConfigType: EConfigType = EConfigType.SHADOWSOCKS

    @Composable
    override fun ScreenContent() {
        val options = rememberFieldOptions()
        val scope = rememberCoroutineScope()
        val uiState = rememberSaveable(saver = ServerUiState.Saver) {
            ServerUiState.from(
                initialConfig = initialConfig
            )
        }.apply {
            configType = EConfigType.SHADOWSOCKS
        }
        val securityOptions = stringArrayResource(R.array.ss_securitys).toList()

        ServerEditorScaffold(
            title = serverConfigType.toString(),
            onSaveClick = { saveServer(uiState) }
        ) {
            EditorSection(stringResource(R.string.server_section_main)) {
                CommonBasicFields(uiState)
            }
            EditorSection(stringResource(R.string.server_section_protocol)) {
                ShadowsocksProtocolFields(uiState, securityOptions)
            }
            EditorSection(stringResource(R.string.server_section_transport)) {
                CommonNetworkFields(uiState, options)
            }
            EditorSection(stringResource(R.string.server_section_security)) {
                CommonStreamSecurityFields(
                    state = uiState,
                    options = options,
                    scope = scope,
                    buildProfileItem = { uiState.toProfileItem(initialConfig) }
                )
            }
        }
    }

    override fun validateProtocolConfig(config: ProfileItem): Boolean = true

    @Composable
    private fun ShadowsocksProtocolFields(
        state: ServerUiState,
        methodOptions: List<String>
    ) {
        FormTextField(
            label = stringResource(R.string.server_lab_id3),
            value = state.password,
            onValueChange = { state.password = it },
            isError = state.isPasswordError,
            supportingText = if (state.isPasswordError) {
                stringResource(R.string.server_field_required)
            } else {
                null
            }
        )
        FormDropdownField(
            stringResource(R.string.server_lab_security),
            state.method,
            methodOptions,
            { state.method = it }
        )
    }
}
