package com.ignis.app

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.ui.theme.IgnisTheme
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.ThemeViewModel
import com.ignis.app.navigation.IgnisNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()

    @javax.inject.Inject lateinit var mediaStartupCheck: com.ignis.app.data.exercise.MediaStartupCheck

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        Log.i(LOG_TAG, "IGNIS started")
        if (savedInstanceState == null) mediaStartupCheck.runInDebug(lifecycleScope)
        setContent {
            val variant by themeViewModel.variant.collectAsStateWithLifecycle()
            IgnisTheme(variant = variant) {
                IgnisNavHost()
            }
        }
    }
}