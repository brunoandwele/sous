package br.com.andwele.sous.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.domain.timer.TimerId
import br.com.andwele.sous.core.ui.ClockText
import br.com.andwele.sous.core.ui.SHARED_RECIPES
import br.com.andwele.sous.core.ui.SousCard
import br.com.andwele.sous.core.ui.SousSpacing
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.core.ui.VoiceOrb
import br.com.andwele.sous.core.ui.VoiceState
import br.com.andwele.sous.core.ui.sousSharedBounds

/** Navigation 3 key of this screen; only :app maps keys to screens. */
data object HomeKey

@Composable
fun HomeScreen(
    cState: HomeState,
    cTimers: TimersState,
    cVoice: VoiceController,
    fnOnTalk: () -> Unit,
    fnOnOpenSettings: () -> Unit,
    fnOnOpenRecipes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tUiState by cState.flUiState.collectAsState()
    val tTimers by cTimers.flUiState.collectAsState()
    val tVoice by cVoice.flUiState.collectAsState()
    HomeContent(
        tUiState = tUiState,
        tTimers = tTimers,
        tVoice = tVoice,
        fnOnTalk = fnOnTalk,
        fnOnStartTimer = { lDurationMs -> cTimers.start(lDurationMs) },
        fnOnCancelTimer = cTimers::cancel,
        fnOnDismissDone = cTimers::clearDone,
        fnOnOpenSettings = fnOnOpenSettings,
        fnOnOpenRecipes = fnOnOpenRecipes,
        modifier = modifier,
    )
}

/**
 * Landscape, two columns. Left: the clock, read from across the kitchen, and the voice dock. Right: what is
 * happening now, one card per activity, with an example phrase while it is empty.
 */
@Composable
internal fun HomeContent(
    tUiState: HomeUiState,
    tTimers: TimersUiState,
    tVoice: VoiceUiState,
    fnOnTalk: () -> Unit,
    fnOnStartTimer: (Long) -> Unit,
    fnOnCancelTimer: (TimerId) -> Unit,
    fnOnDismissDone: () -> Unit,
    fnOnOpenSettings: () -> Unit,
    fnOnOpenRecipes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    Row(
        modifier = modifier
            .fillMaxSize()
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(horizontal = SousSpacing.SCREEN_X, vertical = SousSpacing.SCREEN_Y),
    ) {
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Wordmark(fnOnLongPress = fnOnOpenSettings)
            ClockStage(tUiState)
            VoiceDock(tVoice = tVoice, fnOnTalk = fnOnTalk)
        }
        Spacer(Modifier.width(SousSpacing.GAP * 2))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
        ) {
            TimersCard(
                tTimers = tTimers,
                fnOnStart = fnOnStartTimer,
                fnOnCancel = fnOnCancelTimer,
                fnOnDismissDone = fnOnDismissDone,
            )
            ActivityCard(
                sLabel = stringResource(R.string.home_recipes_label),
                sTitle = stringResource(R.string.home_recipes_title),
                sDetail = stringResource(R.string.home_recipes_example),
                fnOnClick = fnOnOpenRecipes,
                modifier = Modifier.sousSharedBounds(SHARED_RECIPES),
            )
            ActivityCard(
                sLabel = stringResource(R.string.home_music_label),
                sTitle = stringResource(R.string.home_music_empty),
                sDetail = stringResource(R.string.home_music_example),
            )
        }
    }
}

/** A long press opens the settings: hidden from a passing tap, reachable for whoever set the hub up. */
@Composable
private fun Wordmark(fnOnLongPress: () -> Unit) {
    val cColors = SousTheme.cColors
    BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = cColors.cInk)) { append("Sous") }
            withStyle(SpanStyle(color = cColors.cAccent)) { append(".") }
        },
        style = SousTheme.cTypography.cTitle.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.pointerInput(fnOnLongPress) { detectTapGestures(onLongPress = { fnOnLongPress() }) },
    )
}

@Composable
private fun ClockStage(tUiState: HomeUiState) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    val iGreeting = when (tUiState.enGreeting) {
        Greeting.MORNING -> R.string.home_greeting_morning
        Greeting.AFTERNOON -> R.string.home_greeting_afternoon
        Greeting.EVENING -> R.string.home_greeting_evening
    }
    Column {
        BasicText(
            text = stringResource(iGreeting),
            style = cTypography.cTitle.copy(color = cColors.cSecondary),
        )
        ClockText(sTime = tUiState.sTime, cStyle = cTypography.cHero)
        BasicText(
            text = tUiState.sDate,
            style = cTypography.cTitle.copy(color = cColors.cSecondary),
        )
    }
}

@Composable
private fun VoiceDock(tVoice: VoiceUiState, fnOnTalk: () -> Unit) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    val iTitle = when (tVoice.enVoice) {
        VoiceState.IDLE -> R.string.home_voice_hint
        VoiceState.THINKING -> R.string.home_voice_connecting
        VoiceState.LISTENING -> R.string.home_voice_listening
        VoiceState.SPEAKING -> R.string.home_voice_speaking
    }
    val iDetail = when (tVoice.enNotice) {
        null -> if (tVoice.enVoice == VoiceState.IDLE) R.string.home_voice_hint_detail else R.string.home_voice_tap_to_stop
        VoiceNotice.NO_KEY -> R.string.home_voice_no_key
        VoiceNotice.NO_MIC -> R.string.home_voice_no_mic
        VoiceNotice.KEY_REFUSED -> R.string.home_voice_key_refused
        VoiceNotice.UNAVAILABLE -> R.string.home_voice_unavailable
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        VoiceOrb(
            enState = tVoice.enVoice,
            sDescription = stringResource(R.string.home_voice_description),
            fnOnClick = fnOnTalk,
        )
        Spacer(Modifier.width(SousSpacing.GAP))
        Column {
            BasicText(
                text = stringResource(iTitle),
                style = cTypography.cTitle.copy(color = cColors.cInk),
            )
            BasicText(
                text = stringResource(iDetail),
                style = cTypography.cBody.copy(color = cColors.cSecondary),
            )
        }
    }
}

@Composable
private fun ColumnScope.ActivityCard(
    sLabel: String,
    sTitle: String,
    sDetail: String,
    fnOnClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    SousCard(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .then(modifier),
        sOnClickLabel = if (fnOnClick != null) sTitle else null,
        fnOnClick = fnOnClick,
    ) {
        BasicText(text = sLabel.uppercase(), style = cTypography.cLabel.copy(color = cColors.cSecondary))
        Spacer(Modifier.weight(1f))
        BasicText(text = sTitle, style = cTypography.cTitle.copy(color = cColors.cInk))
        Spacer(Modifier.height(8.dp))
        BasicText(text = sDetail, style = cTypography.cBody.copy(color = cColors.cSecondary))
    }
}

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun HomeContentPreview() {
    SousTheme {
        HomeContent(
            tUiState = HomeUiState(
                sTime = "14:32",
                sDate = "domingo, 29 de novembro",
                enGreeting = Greeting.AFTERNOON,
            ),
            tTimers = TimersUiState(
                lsRows = listOf(
                    TimerRow(cId = TimerId(1), sRemaining = "0:00", lDurationMs = 180_000, blIsDone = true),
                    TimerRow(cId = TimerId(2), sRemaining = "7:42", lDurationMs = 600_000, blIsDone = false),
                ),
                blCanAdd = true,
            ),
            tVoice = VoiceUiState(enVoice = VoiceState.LISTENING, enNotice = null),
            fnOnTalk = {},
            fnOnStartTimer = {},
            fnOnCancelTimer = {},
            fnOnDismissDone = {},
            fnOnOpenSettings = {},
            fnOnOpenRecipes = {},
        )
    }
}
