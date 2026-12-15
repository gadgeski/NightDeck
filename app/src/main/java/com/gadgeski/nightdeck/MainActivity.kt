package com.gadgeski.nightdeck

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gadgeski.nightdeck.data.BackgroundMode
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.toArgb
import com.gadgeski.nightdeck.ui.NightDeckScreen
import com.gadgeski.nightdeck.ui.NightDeckViewModel
import com.gadgeski.nightdeck.ui.theme.ConsoleBackground
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme
import androidx.compose.ui.graphics.Color
import com.gadgeski.nightdeck.ui.theme.DefaultNightDeckColors

class MainActivity : ComponentActivity() {

    private val viewModel: NightDeckViewModel by viewModels {
        NightDeckViewModel.Factory(application)
    }

    // ホーム操作を画面に通知する。連続した操作も区別する。
    private val homeResetSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ステータスバー・ナビゲーションバーを背景色(#0B0D10)で統一
        val consoleBgArgb = ConsoleBackground.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(consoleBgArgb),
            navigationBarStyle = SystemBarStyle.dark(consoleBgArgb)
        )

        setContent {
            NightDeckTheme(
                colors = DefaultNightDeckColors.copy(accent = Color(0xFFFF9F24))
            ) {
                val listState = rememberLazyListState()
                val mode by viewModel.backgroundMode.collectAsStateWithLifecycle()
                LaunchedEffect(mode) {
                    val flag = WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                    when (mode) {
                        null -> Unit
                        BackgroundMode.SYSTEM -> window.addFlags(flag)
                        BackgroundMode.CONTOUR, BackgroundMode.SOLID -> window.clearFlags(flag)
                    }
                }

                NightDeckScreen(
                    viewModel = viewModel,
                    backgroundMode = mode,
                    listState = listState,
                    homeResetSignal = homeResetSignal.intValue
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // ホーム画面上で再度ホームボタンが押されたら検索・メニューをリセットして先頭へ戻す
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.resetConsole()
            homeResetSignal.intValue += 1
        }
    }
}