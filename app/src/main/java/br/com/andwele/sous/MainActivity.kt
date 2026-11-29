package br.com.andwele.sous

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import br.com.andwele.sous.core.domain.telemetry.info
import br.com.andwele.sous.core.domain.telemetry.trace
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.feature.home.HomeKey
import br.com.andwele.sous.feature.home.HomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cContainer = (application as SousApplication).cContainer
        cContainer.cTracer.trace("MainActivity.onCreate") {
            enableEdgeToEdge()
            setContent {
                SousTheme {
                    SousNavDisplay(cContainer)
                }
            }
        }
        cContainer.cLogger.info("app") { "event=activity_created restored=${savedInstanceState != null}" }
    }
}

/**
 * Each feature owns its key; this is the only place that maps keys to screens. Keys are plain objects: the back
 * stack is not saved across process death yet, so they need no serialization.
 */
@Composable
private fun SousNavDisplay(cContainer: AppContainer) {
    val lsBackStack = remember { mutableStateListOf<Any>(HomeKey) }
    NavDisplay(
        backStack = lsBackStack,
        onBack = { lsBackStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<HomeKey> { HomeScreen(cState = cContainer.cHomeState, cTimers = cContainer.cTimersState) }
        },
    )
}
