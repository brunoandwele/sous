package br.com.andwele.sous.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.domain.timer.TimerId
import br.com.andwele.sous.core.ui.SousCard
import br.com.andwele.sous.core.ui.SousShape
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.core.ui.SousPill

/** One-tap presets, in minutes. Voice covers every other duration. */
private val PRESET_MINUTES = listOf(1, 3, 5, 10)

/**
 * Timers card. Empty: an example phrase. One timer: big digits, readable from the stove. More: one line
 * each, soonest first. A finished timer turns volt and waits for a tap on "Pronto".
 */
@Composable
internal fun ColumnScope.TimersCard(
    tTimers: TimersUiState,
    fnOnStart: (Long) -> Unit,
    fnOnCancel: (TimerId) -> Unit,
    fnOnDismissDone: () -> Unit,
) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    SousCard(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
    ) {
        BasicText(
            text = stringResource(R.string.home_timers_label).uppercase(),
            style = cTypography.cLabel.copy(color = cColors.cSecondary),
        )
        Spacer(Modifier.weight(1f))
        when (tTimers.lsRows.size) {
            0 -> {
                BasicText(text = stringResource(R.string.home_timers_empty), style = cTypography.cTitle.copy(color = cColors.cInk))
                Spacer(Modifier.height(8.dp))
                BasicText(
                    text = stringResource(R.string.home_timers_example),
                    style = cTypography.cBody.copy(color = cColors.cSecondary),
                )
            }
            1 -> SoloTimer(tRow = tTimers.lsRows.first(), fnOnCancel = fnOnCancel, fnOnDismissDone = fnOnDismissDone)
            else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tTimers.lsRows.forEach { tRow ->
                    TimerLine(tRow = tRow, fnOnCancel = fnOnCancel, fnOnDismissDone = fnOnDismissDone)
                }
            }
        }
        if (tTimers.blCanAdd) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PRESET_MINUTES.forEach { iMinutes ->
                    SousPill(
                        sText = stringResource(R.string.home_timer_minutes, iMinutes),
                        fnOnClick = { fnOnStart(iMinutes * 60_000L) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SoloTimer(tRow: TimerRow, fnOnCancel: (TimerId) -> Unit, fnOnDismissDone: () -> Unit) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = tRow.sRemaining,
                style = cTypography.cDisplay.copy(color = if (tRow.blIsDone) cColors.cAccent else cColors.cInk),
            )
            BasicText(text = durationLabel(tRow.lDurationMs), style = cTypography.cBody.copy(color = cColors.cSecondary))
        }
        TimerAction(tRow = tRow, fnOnCancel = fnOnCancel, fnOnDismissDone = fnOnDismissDone)
    }
}

@Composable
private fun TimerLine(tRow: TimerRow, fnOnCancel: (TimerId) -> Unit, fnOnDismissDone: () -> Unit) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SousShape.MIN_TARGET),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = tRow.sRemaining,
            style = cTypography.cTitle.copy(
                color = if (tRow.blIsDone) cColors.cAccent else cColors.cInk,
                fontFeatureSettings = "tnum",
            ),
        )
        Spacer(Modifier.width(16.dp))
        BasicText(
            text = durationLabel(tRow.lDurationMs),
            style = cTypography.cBody.copy(color = cColors.cSecondary),
            modifier = Modifier.weight(1f),
        )
        TimerAction(tRow = tRow, fnOnCancel = fnOnCancel, fnOnDismissDone = fnOnDismissDone)
    }
}

@Composable
private fun TimerAction(tRow: TimerRow, fnOnCancel: (TimerId) -> Unit, fnOnDismissDone: () -> Unit) {
    if (tRow.blIsDone) {
        SousPill(sText = stringResource(R.string.home_timer_done), blIsActive = true, fnOnClick = fnOnDismissDone)
    } else {
        SousPill(sText = stringResource(R.string.home_timer_cancel), fnOnClick = { fnOnCancel(tRow.cId) })
    }
}

@Composable
private fun durationLabel(lDurationMs: Long): String {
    val lSeconds = lDurationMs / 1_000
    return if (lSeconds % 60 == 0L) {
        stringResource(R.string.home_timer_minutes, (lSeconds / 60).toInt())
    } else {
        stringResource(R.string.home_timer_seconds, lSeconds.toInt())
    }
}
