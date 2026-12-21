package com.dannx.walls

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.ui.AppRoot
import com.dannx.walls.ui.LocalWindowSizeClass
import com.dannx.walls.ui.theme.DannXTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory(application)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startTab = intent?.getStringExtra(EXTRA_TAB) ?: ""
        val startWallpaperId = intent?.getStringExtra(EXTRA_WALLPAPER_ID) ?: ""
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val darkTheme = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // El tamaño de ventana cambia con la configuración, no con cada
            // emisión del ViewModel: recalcularlo en cada recomposición de la
            // raíz sumaba trabajo al abrir la app y al cambiar de pestaña.
            val configuration = LocalConfiguration.current
            val windowSizeClass = remember(configuration) {
                calculateWindowSizeClass(this)
            }
            DannXTheme(
                darkTheme = darkTheme,
                liteMode = state.liteMode,
                colorSeed = state.colorSeed,
                paletteStyle = state.paletteStyle,
                contrastLevel = state.contrastLevel,
                amoled = state.amoled,
                syncWithWallpaper = state.syncWithWallpaper,
                activeWallpaperColor = state.activeWallpaperColor,
                activeSystemWallpaperId = state.activeSystemWallpaperId,
            ) {
                CompositionLocalProvider(LocalWindowSizeClass provides windowSizeClass) {
                    AppRoot(
                        viewModel = viewModel,
                        state = state,
                        startTab = startTab,
                        startWallpaperId = startWallpaperId,
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_TAB = "dannx.extra.TAB"
        const val EXTRA_WALLPAPER_ID = "dannx.extra.WALLPAPER_ID"
    }
}
