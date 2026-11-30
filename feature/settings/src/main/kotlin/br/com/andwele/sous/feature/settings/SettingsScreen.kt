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

/** One key card: its status, what to say about it and what its buttons do. */
internal data class KeyCardModel(
    val cStatus: KeyStatus,
    val iLabel: Int,
    val iInvalid: Int,
    val iHint: Int,
    val fnOnSave: (String) -> Unit,
    val fnOnClear: () -> Unit,
)

@Composable
fun SettingsScreen(
    cState: SettingsState,
    fnOnBack: () -> Unit,
    fnOnOpenOtherHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(cState) { cState.load() }
    val cGeminiStatus by cState.cGeminiKey.flKeyStatus.collectAsState()
    val cSearchStatus by cState.cSearchKey.flKeyStatus.collectAsState()
    SettingsContent(
        lsCards = listOf(
            KeyCardModel(
                cStatus = cGeminiStatus,
                iLabel = R.string.settings_key_label,
                iInvalid = R.string.settings_key_invalid,
                iHint = R.string.settings_key_hint,
                fnOnSave = cState.cGeminiKey::save,
                fnOnClear = cState.cGeminiKey::clear,
            ),
            KeyCardModel(
                cStatus = cSearchStatus,
                iLabel = R.string.settings_search_key_label,
                iInvalid = R.string.settings_search_key_invalid,
                iHint = R.string.settings_search_key_hint,
                fnOnSave = cState.cSearchKey::save,
                fnOnClear = cState.cSearchKey::clear,
            ),
        ),
        fnOnBack = fnOnBack,
        fnOnOpenOtherHome = fnOnOpenOtherHome,
        modifier = modifier,
    )
}

@Composable
internal fun SettingsContent(
    lsCards: List<KeyCardModel>,
    fnOnBack: () -> Unit,
    fnOnOpenOtherHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(horizontal = SousSpacing.SCREEN_X, vertical = SousSpacing.SCREEN_Y),
        verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
        ) {
            BasicText(
                text = stringResource(R.string.settings_title),
                style = SousTheme.cTypography.cTitle.copy(color = cColors.cInk),
                modifier = Modifier.weight(1f),
            )
            // The way out while Sous is the home screen: the system picker of home apps.
            SousPill(sText = stringResource(R.string.settings_other_home), fnOnClick = fnOnOpenOtherHome)
            SousPill(sText = stringResource(R.string.settings_back), fnOnClick = fnOnBack)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SousSpacing.GAP)) {
            lsCards.forEach { tCard -> KeyCard(tCard = tCard, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun KeyCard(tCard: KeyCardModel, modifier: Modifier = Modifier) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    // Plain remember, not rememberSaveable: the typed key must never land in the saved-state bundle.
    var sInput by remember { mutableStateOf("") }
    val fnSave = {
        tCard.fnOnSave(sInput)
        sInput = ""
    }
    SousCard(modifier = modifier) {
        BasicText(
            text = stringResource(tCard.iLabel).uppercase(),
            style = cTypography.cLabel.copy(color = cColors.cSecondary),
        )
        Spacer(Modifier.padding(top = 12.dp))
        BasicText(text = statusText(tCard), style = cTypography.cTitle.copy(color = cColors.cInk))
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
        BasicText(text = stringResource(tCard.iHint), style = cTypography.cBody.copy(color = cColors.cSecondary))
        Spacer(Modifier.padding(top = SousSpacing.GAP))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SousPill(
                sText = stringResource(R.string.settings_key_save),
                blIsActive = sInput.isNotBlank(),
                fnOnClick = fnSave,
            )
            if (tCard.cStatus is KeyStatus.Saved) {
                SousPill(sText = stringResource(R.string.settings_key_clear), fnOnClick = tCard.fnOnClear)
            }
        }
    }
}

@Composable
private fun statusText(tCard: KeyCardModel): String = when (val cStatus = tCard.cStatus) {
    KeyStatus.Loading -> stringResource(R.string.settings_key_loading)
    KeyStatus.Missing -> stringResource(R.string.settings_key_missing)
    is KeyStatus.Saved -> stringResource(R.string.settings_key_saved, cStatus.sTail)
    KeyStatus.Invalid -> stringResource(tCard.iInvalid)
    KeyStatus.Unavailable -> stringResource(R.string.settings_key_unavailable)
}

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun SettingsContentPreview() {
    SousTheme {
        SettingsContent(
            lsCards = listOf(
                KeyCardModel(
                    cStatus = KeyStatus.Saved(sTail = "x9Q_"),
                    iLabel = R.string.settings_key_label,
                    iInvalid = R.string.settings_key_invalid,
                    iHint = R.string.settings_key_hint,
                    fnOnSave = {},
                    fnOnClear = {},
                ),
                KeyCardModel(
                    cStatus = KeyStatus.Missing,
                    iLabel = R.string.settings_search_key_label,
                    iInvalid = R.string.settings_search_key_invalid,
                    iHint = R.string.settings_search_key_hint,
                    fnOnSave = {},
                    fnOnClear = {},
                ),
            ),
            fnOnBack = {},
            fnOnOpenOtherHome = {},
        )
    }
}
