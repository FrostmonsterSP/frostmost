package pro.depworks.frostmost.ui.server

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.ui.compose.FormTextField

class ServerSocksActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::ServerSocksSection)
}

internal class ServerSocksSection(environment: SectionEnvironment) : BaseServerSection(environment) {
    override val serverConfigType: EConfigType = EConfigType.SOCKS

    @Composable
    override fun ScreenContent() {
        val uiState = rememberSaveable(saver = ServerUiState.Saver) {
            ServerUiState.from(
                initialConfig = initialConfig
            )
        }.apply {
            configType = serverConfigType
        }

        ServerEditorScaffold(
            title = serverConfigType.toString(),
            onSaveClick = { saveServer(uiState) }
        ) {
            EditorSection(stringResource(R.string.server_section_main)) {
                CommonBasicFields(uiState)
            }
            EditorSection(stringResource(R.string.server_section_protocol)) {
                SocksProtocolFields(uiState)
            }
        }
    }

    @Composable
    private fun SocksProtocolFields(state: ServerUiState) {
        FormTextField(
            stringResource(R.string.server_lab_security4),
            state.username,
            { state.username = it }
        )
        FormTextField(
            stringResource(R.string.server_lab_id4),
            state.password,
            { state.password = it },
            isError = state.isPasswordError,
            supportingText = if (state.isPasswordError) {
                stringResource(R.string.server_field_required)
            } else {
                null
            }
        )
    }
}
