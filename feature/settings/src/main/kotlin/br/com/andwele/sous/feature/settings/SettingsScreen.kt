package br.com.andwele.sous.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.ui.SousCard
import br.com.andwele.sous.core.ui.SousPill
import br.com.andwele.sous.core.ui.SousShape
import br.com.andwele.sous.core.ui.SousSpacing
import br.com.andwele.sous.core.ui.SousTheme

/** Navigation 3 key of this screen; only :app maps keys to screens. */
data object SettingsKey

@Composable
fun SettingsScreen(cState: SettingsState, fnOnBack: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(cState) { cState.load() }
    val cStatus by cState.flKeyStatus.collectAsState()
    SettingsContent(
        cStatus = cStatus,
        fnOnSave = cState::save,
        fnOnClear = cState::clear,
        fnOnBack = fnOnBack,
        modifier = modifier,
    )
}

@Composable
internal fun SettingsContent(
    cStatus: KeyStatus,
    fnOnSave: (String) -> Unit,
    fnOnClear: () -> Unit,
    fnOnBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    // Plain remember, not rememberSaveable: the typed key must never land in the saved-state bundle.
    var sInput by remember { mutableStateOf("") }
    val fnSave = {
        fnOnSave(sInput)
        sInput = ""
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(horizontal = SousSpacing.SCREEN_X, vertical = SousSpacing.SCREEN_Y),
        verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = stringResource(R.string.settings_title),
                style = cTypography.cTitle.copy(color = cColors.cInk),
                modifier = Modifier.weight(1f),
            )
            SousPill(sText = stringResource(R.string.settings_back), fnOnClick = fnOnBack)
        }
        SousCard(modifier = Modifier.widthIn(max = 760.dp)) {
            BasicText(
                text = stringResource(R.string.settings_key_label).uppercase(),
                style = cTypography.cLabel.copy(color = cColors.cSecondary),
            )
            Spacer(Modifier.padding(top = 12.dp))
            BasicText(text = statusText(cStatus), style = cTypography.cTitle.copy(color = cColors.cInk))
            Spacer(Modifier.padding(top = SousSpacing.GAP))
            BasicTextField(
                value = sInput,
                onValueChange = { sInput = it },
                singleLine = true,
                textStyle = cTypography.cBody.copy(color = cColors.cInk),
                cursorBrush = SolidColor(cColors.cAccent),
                // Password type keeps the keyboard from learning or suggesting the key.
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { fnSave() }),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { fnInnerField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SousShape.MIN_TARGET)
                            .border(SousShape.HAIRLINE_WIDTH, cColors.cHairline, SousShape.PILL)
                            .padding(horizontal = SousSpacing.PILL_PADDING_X),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (sInput.isEmpty()) {
                            BasicText(
                                text = stringResource(R.string.settings_key_placeholder),
                                style = cTypography.cBody.copy(color = cColors.cSecondary),
                            )
                        }
                        fnInnerField()
                    }
                },
            )
            Spacer(Modifier.padding(top = 12.dp))
            BasicText(
                text = stringResource(R.string.settings_key_hint),
                style = cTypography.cBody.copy(color = cColors.cSecondary),
            )
            Spacer(Modifier.padding(top = SousSpacing.GAP))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SousPill(
                    sText = stringResource(R.string.settings_key_save),
                    blIsActive = sInput.isNotBlank(),
                    fnOnClick = fnSave,
                )
                if (cStatus is KeyStatus.Saved) {
                    SousPill(sText = stringResource(R.string.settings_key_clear), fnOnClick = fnOnClear)
                }
            }
        }
    }
}

@Composable
private fun statusText(cStatus: KeyStatus): String = when (cStatus) {
    KeyStatus.Loading -> stringResource(R.string.settings_key_loading)
    KeyStatus.Missing -> stringResource(R.string.settings_key_missing)
    is KeyStatus.Saved -> stringResource(R.string.settings_key_saved, cStatus.sTail)
    KeyStatus.Invalid -> stringResource(R.string.settings_key_invalid)
    KeyStatus.Unavailable -> stringResource(R.string.settings_key_unavailable)
}

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun SettingsContentPreview() {
    SousTheme {
        SettingsContent(cStatus = KeyStatus.Saved(sTail = "x9Q_"), fnOnSave = {}, fnOnClear = {}, fnOnBack = {})
    }
}
