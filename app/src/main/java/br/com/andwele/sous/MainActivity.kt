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

/**
 * Navigation keys. Plain objects: the back stack is not saved across process death yet, so the keys need no
 * serialization (rememberNavBackStack would require @Serializable NavKeys and the serialization plugin).
 */
data object HomeKey

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cContainer = (application as SousApplication).cContainer
        cContainer.cTracer.trace("MainActivity.onCreate") {
            enableEdgeToEdge()
            setContent {
                SousTheme {
                    SousNavDisplay()
                }
            }
        }
        cContainer.cLogger.info("app") { "event=activity_created restored=${savedInstanceState != null}" }
    }
}

@Composable
private fun SousNavDisplay() {
    val lsBackStack = remember { mutableStateListOf<Any>(HomeKey) }
    NavDisplay(
        backStack = lsBackStack,
        onBack = { lsBackStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<HomeKey> { HomeScreen() }
        },
    )
}
