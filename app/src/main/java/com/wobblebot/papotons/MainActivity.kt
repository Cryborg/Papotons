package com.wobblebot.papotons

import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wobblebot.papotons.apps.InstalledApps
import com.wobblebot.papotons.apps.LocalAppAvailability
import com.wobblebot.papotons.apps.LocalAppIconLoader
import com.wobblebot.papotons.apps.LocalAppIcons
import com.wobblebot.papotons.apps.LocalAppLabels
import com.wobblebot.papotons.data.pictogram.PictogramImages
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.ui.board.BoardRoute
import com.wobblebot.papotons.ui.board.BoardViewModel
import com.wobblebot.papotons.data.photo.CellPhotos
import com.wobblebot.papotons.print.BoardPrinter
import com.wobblebot.papotons.ui.board.DisplayedBoard
import com.wobblebot.papotons.ui.board.isCompactHeight
import com.wobblebot.papotons.ui.board.LocalPhotoImages
import com.wobblebot.papotons.ui.board.LocalPhotoLoader
import com.wobblebot.papotons.ui.board.LocalPictogramImages
import com.wobblebot.papotons.ui.board.LocalPictogramLoader
import com.wobblebot.papotons.ui.applySystemBarAppearance
import com.wobblebot.papotons.ui.hideNavigationBar
import com.wobblebot.papotons.ui.setStatusBarHidden
import com.wobblebot.papotons.ui.splash.StudioSplashScreen
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import com.wobblebot.papotons.ui.theme.ThemeViewModel
import com.wobblebot.papotons.update.InAppUpdateManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * L'activité unique : splash du studio, bord à bord, mise à jour proposée dans les Réglages.
 * Les écrans sont des composables ; ce fichier ne fait que brancher les briques.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var pictogramImages: PictogramImages

    @Inject
    lateinit var cellPhotos: CellPhotos

    @Inject
    lateinit var boardPrinter: BoardPrinter

    @Inject
    lateinit var installedApps: InstalledApps

    private lateinit var inAppUpdateManager: InAppUpdateManager

    private var isStatusBarHidden = false

    private val themeViewModel: ThemeViewModel by viewModels()

    private val updateResultLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { _ ->
            // Une réponse de Play ne sert qu'une fois, on en redemande une.
            inAppUpdateManager.refreshStatus()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // AVANT super.onCreate, sinon le thème de splash reste en place.
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // The studio card already hides the theme on a cold start; this is for a return after process
        // death (no card): the first frame is in the retained theme, not a flash of light.
        val theme = themeViewModel.theme
        splashScreen.setKeepOnScreenCondition { theme.value == null }
        // Each screen then consumes its own insets.
        enableEdgeToEdge()
        applySystemBars()
        // Les touches de volume règlent la voix (flux média), pas la sonnerie, même quand rien ne joue.
        volumeControlStream = AudioManager.STREAM_MUSIC
        inAppUpdateManager = InAppUpdateManager(this)
        setContent {
            val chosenTheme by theme.collectAsStateWithLifecycle()
            val isDark = (chosenTheme ?: ThemeChoice.LIGHT).isDark(isSystemInDarkTheme())
            val view = LocalView.current
            SideEffect { applySystemBarAppearance(window, view, isDark) }
            val isWindowLow = isCompactHeight(LocalWindowInfo.current.containerDpSize.height)
            SideEffect {
                isStatusBarHidden = isWindowLow
                applySystemBars()
            }
            PapotonsTheme(isDark) {
                CompositionLocalProvider(
                    LocalPictogramImages provides pictogramImages::image,
                    LocalPictogramLoader provides pictogramImages::ensureLoaded,
                    LocalPhotoImages provides cellPhotos::image,
                    LocalPhotoLoader provides cellPhotos::ensureLoaded,
                    LocalAppIcons provides installedApps::icon,
                    LocalAppIconLoader provides installedApps::ensureIconLoaded,
                    LocalAppAvailability provides installedApps::availability,
                    LocalAppLabels provides installedApps::label,
                ) {
                    PapotonsApp(
                        inAppUpdateManager,
                        onStartUpdate = { inAppUpdateManager.startUpdate(updateResultLauncher) },
                        onPrintBoard = { board -> boardPrinter.print(this, board) },
                        onWriteSharedBoard = boardPrinter::writeSharedPdf,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        inAppUpdateManager.refreshStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Before Android 11, a hidden bar comes back for good when another window gives the focus back.
        if (hasFocus) applySystemBars()
    }

    private fun applySystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        hideNavigationBar(controller)
        setStatusBarHidden(controller, isStatusBarHidden)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::inAppUpdateManager.isInitialized) inAppUpdateManager.unregister()
    }
}

@Composable
private fun PapotonsApp(
    inAppUpdateManager: InAppUpdateManager,
    onStartUpdate: () -> Unit,
    onPrintBoard: (DisplayedBoard) -> Boolean,
    onWriteSharedBoard: suspend (DisplayedBoard) -> Uri,
) {
    // rememberSaveable : une rotation ou un changement de langue ne rejoue pas le carton du studio.
    var isSplashFinished by rememberSaveable { mutableStateOf(false) }
    // La mise à jour ne se montre que dans les Réglages, jamais devant la grille de l'enfant.
    val updateStatus by inAppUpdateManager.status.collectAsStateWithLifecycle()
    val boardViewModel: BoardViewModel = hiltViewModel()
    val boardState by boardViewModel.uiState.collectAsStateWithLifecycle()

    Box {
        // The splash only blocks touch: TalkBack and switch access would still reach, and speak, hidden cells.
        Box(modifier = if (isSplashFinished) Modifier else Modifier.clearAndSetSemantics {}) {
            BoardRoute(
                viewModel = boardViewModel,
                state = boardState,
                updateStatus = updateStatus,
                onStartUpdate = onStartUpdate,
                onInstallUpdate = inAppUpdateManager::completeUpdate,
                onPrintBoard = onPrintBoard,
                onWriteSharedBoard = onWriteSharedBoard,
            )
        }
        // Dernier enfant de la Box : dessiné au-dessus, il reçoit les taps en premier.
        if (!isSplashFinished) {
            StudioSplashScreen(onFinished = { isSplashFinished = true })
        }
    }
}
