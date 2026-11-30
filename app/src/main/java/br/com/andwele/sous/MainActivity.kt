package br.com.andwele.sous

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.telemetry.info
import br.com.andwele.sous.core.domain.telemetry.trace
import br.com.andwele.sous.core.ui.LocalSousScreenScope
import br.com.andwele.sous.core.ui.LocalSousSharedScope
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.core.ui.sousPop
import br.com.andwele.sous.core.ui.sousPush
import br.com.andwele.sous.feature.home.HomeKey
import br.com.andwele.sous.feature.home.HomeScreen
import br.com.andwele.sous.feature.recipes.RecipeBookKey
import br.com.andwele.sous.feature.recipes.RecipeBookScreen
import br.com.andwele.sous.feature.recipes.RecipeKey
import br.com.andwele.sous.feature.recipes.RecipeScreen
import br.com.andwele.sous.feature.settings.SettingsKey
import br.com.andwele.sous.feature.settings.SettingsScreen
import br.com.andwele.sous.gateway.search.PhotoLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cContainer = (application as SousApplication).cContainer
        cContainer.cTracer.trace("MainActivity.onCreate") {
            enableEdgeToEdge()
            enterKioskWindow()
            setContent {
                SousTheme {
                    SousNavDisplay(cContainer)
                }
            }
        }
        cContainer.cLogger.info("app") { "event=activity_created restored=${savedInstanceState != null}" }
    }

    /**
     * A kitchen hub is read from across the room: the screen never sleeps while Sous is in front, and the system
     * bars stay hidden until a swipe from the edge brings them back for a moment.
     */
    private fun enterKioskWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * Each feature owns its key; this is the only place that maps keys to screens. Keys are plain objects: the back
 * stack is not saved across process death yet, so they need no serialization.
 */
@Composable
private fun SousNavDisplay(cContainer: AppContainer) {
    val lsBackStack = remember { mutableStateListOf<Any>(HomeKey) }
    val cContext = LocalContext.current
    // Android 6 asks for the microphone at the first tap on the orb, not at launch.
    val cMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { blGranted ->
        if (blGranted) cContainer.cVoice.onTalk() else cContainer.cVoice.onMicDenied()
    }
    val fnOnTalk = {
        val iGranted = ContextCompat.checkSelfPermission(cContext, Manifest.permission.RECORD_AUDIO)
        if (iGranted == PackageManager.PERMISSION_GRANTED) {
            cContainer.cVoice.onTalk()
        } else {
            cMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // A recipe sent by voice brings its screen forward, wherever the cook is.
    LaunchedEffect(cContainer) {
        cContainer.cRecipeState.flOpenRequests.collect {
            if (lsBackStack.last() != RecipeKey) lsBackStack.add(RecipeKey)
        }
    }
    val blAnimate = SousTheme.blAnimationsEnabled
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSousSharedScope provides this) {
            SousScreens(lsBackStack, cContainer, fnOnTalk, blAnimate, cSharedScope = this)
        }
    }
}

@Composable
private fun SousScreens(
    lsBackStack: SnapshotStateList<Any>,
    cContainer: AppContainer,
    fnOnTalk: () -> Unit,
    blAnimate: Boolean,
    cSharedScope: SharedTransitionScope,
) {
    val cContext = LocalContext.current
    NavDisplay(
        backStack = lsBackStack,
        onBack = { lsBackStack.popUnlessRoot() },
        sharedTransitionScope = cSharedScope,
        transitionSpec = { sousPush(blAnimate) },
        popTransitionSpec = { sousPop(blAnimate) },
        predictivePopTransitionSpec = { sousPop(blAnimate) },
        entryProvider = entryProvider {
            entry<HomeKey> {
                Screen {
                    HomeScreen(
                        cState = cContainer.cHomeState,
                        cTimers = cContainer.cTimersState,
                        cVoice = cContainer.cVoice,
                        fnOnTalk = fnOnTalk,
                        fnOnOpenSettings = { lsBackStack.add(SettingsKey) },
                        fnOnOpenRecipes = { lsBackStack.add(RecipeBookKey) },
                    )
                }
            }
            entry<RecipeBookKey> {
                Screen {
                    RecipeBookScreen(
                        cState = cContainer.cRecipeBookState,
                        // Showing a recipe asks for its screen, which the open-request collector pushes.
                        fnOnOpen = cContainer.cRecipeState::show,
                        fnOnBack = { lsBackStack.popUnlessRoot() },
                    )
                }
            }
            entry<RecipeKey> {
                Screen {
                    RecipeScreen(
                        cState = cContainer.cRecipeState,
                        fnStartTimer = { lDurationMs, sLabel -> cContainer.cTimersState.start(lDurationMs, sLabel) },
                        fnOnBack = { lsBackStack.popUnlessRoot() },
                        fnPhoto = { sUrl -> rememberPhoto(cContainer.cPhotoLoader, sUrl) },
                    )
                }
            }
            entry<SettingsKey> {
                Screen {
                    SettingsScreen(
                        cState = cContainer.cSettingsState,
                        fnOnBack = { lsBackStack.popUnlessRoot() },
                        fnOnOpenOtherHome = { cContext.openHomeSettings() },
                    )
                }
            }
        },
    )
}

/** Hands the screen's own enter/exit animation to [sousSharedBounds] inside it. */
@Composable
private fun Screen(fnContent: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSousScreenScope provides LocalNavAnimatedContentScope.current, content = fnContent)
}

/** The photo at [sUrl], decoded small off the main thread; null while it loads, when it fails or without a URL. */
@Composable
private fun rememberPhoto(cLoader: PhotoLoader, sUrl: String?): ImageBitmap? =
    produceState<ImageBitmap?>(initialValue = null, sUrl) {
        value = sUrl?.let { (cLoader.load(it) as? Outcome.Success)?.cValue?.asImageBitmap() }
    }.value

/** Opens the system list of home apps, falling back to the Settings app on ROMs that removed that screen. */
private fun Context.openHomeSettings() {
    try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (eMissing: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
