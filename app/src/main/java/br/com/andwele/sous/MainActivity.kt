package br.com.andwele.sous

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import br.com.andwele.sous.core.domain.telemetry.info
import br.com.andwele.sous.core.domain.telemetry.trace
import br.com.andwele.sous.ui.theme.SousTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cContainer = (application as SousApplication).cContainer
        cContainer.cTracer.trace("MainActivity.onCreate") {
            enableEdgeToEdge()
            setContent {
                SousTheme {
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        Greeting(
                            name = "Android",
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
        cContainer.cLogger.info("app") { "event=activity_created restored=${savedInstanceState != null}" }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    SousTheme {
        Greeting("Android")
    }
}