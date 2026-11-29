package br.com.andwele.sous

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.ui.SousTheme

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The wordmark: "Sous" in ink, the dot in volt.
        BasicText(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = cColors.cInk)) { append("Sous") }
                withStyle(SpanStyle(color = cColors.cAccent)) { append(".") }
            },
            style = cTypography.cDisplay.copy(fontWeight = FontWeight.SemiBold),
        )
        Spacer(Modifier.height(16.dp))
        BasicText(
            text = stringResource(R.string.home_ready),
            style = cTypography.cBody.copy(color = cColors.cSecondary),
        )
    }
}

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    SousTheme {
        HomeScreen()
    }
}
