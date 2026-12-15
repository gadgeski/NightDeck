package com.gadgeski.nightdeck.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gadgeski.nightdeck.data.BackgroundMode
import com.gadgeski.nightdeck.data.FavoritesStore
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class SettingsPage(val title: String) {
    MENU("NIGHTDECK"), GUIDE("USER GUIDE"), ABOUT("ABOUT"), BACKGROUND("BACKGROUND")
}

@Composable
internal fun NightDeckSettings(
    current: BackgroundMode?,
    onSelect: (BackgroundMode) -> Unit,
    onClose: () -> Unit
) {
    var page by remember { mutableStateOf(SettingsPage.MENU) }
    val back: () -> Unit = {
        if (page == SettingsPage.MENU) onClose() else page = SettingsPage.MENU
    }
    val openBackground: () -> Unit = { page = SettingsPage.BACKGROUND }
    if (page == SettingsPage.BACKGROUND && current != null) {
        BackgroundPicker(
            current = current,
            onSelect = { mode ->
                if (mode != current) onSelect(mode)
                onClose()
            },
            onDismiss = back
        )
        return
    }

    val colors = NightDeckTheme.colors
    val type = NightDeckTheme.typography
    val shape = RoundedCornerShape(16.dp)
    Dialog(onDismissRequest = back) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background, shape)
                .border(1.dp, colors.accent, shape)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            BasicText(
                text = page.title,
                style = type.menuTitle.copy(color = colors.accent),
                modifier = Modifier.padding(vertical = 12.dp).semantics { heading() }
            )
            // 本文だけをスクロールさせ、長いガイドでも戻る操作を表示する。
            key(page) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    when (page) {
                        SettingsPage.MENU -> {
                            SettingsButton("[1] BACKGROUND", "背景設定", openBackground)
                            SettingsButton("[2] USER GUIDE", "使い方") { page = SettingsPage.GUIDE }
                            SettingsButton("[3] ABOUT", "アプリ情報") { page = SettingsPage.ABOUT }
                        }
                        SettingsPage.GUIDE -> UserGuide(openBackground)
                        SettingsPage.ABOUT -> AboutNightDeck()
                        SettingsPage.BACKGROUND -> SettingsText("背景設定を読み込んでいます…")
                    }
                }
            }
            SettingsButton(
                label = if (page == SettingsPage.MENU) "[ESC] 閉じる" else "← メニューに戻る",
                onClick = back
            )
        }
    }
}

@Composable
private fun SettingsButton(label: String, detail: String? = null, onClick: () -> Unit) {
    val colors = NightDeckTheme.colors
    val type = NightDeckTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 12.dp)
    ) {
        BasicText(text = label, style = type.menuItem.copy(color = colors.accent))
        if (detail != null) {
            BasicText(
                text = detail,
                style = type.appRowLabel.copy(color = colors.text),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun SettingsText(body: String, title: String? = null) {
    val colors = NightDeckTheme.colors
    val type = NightDeckTheme.typography
    if (title != null) {
        BasicText(
            text = title,
            style = type.menuTitle.copy(color = colors.accent),
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() }
        )
    }
    BasicText(
        text = body,
        style = type.appRowLabel.copy(color = colors.text, lineHeight = 22.sp),
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun UserGuide(openBackground: () -> Unit) {
    SettingsText(
        title = "背景を変える",
        body = "右上の「NIGHTDECK ▾」か電池表示をタップし、BACKGROUND を選びます。端末の壁紙、等高線、単色から選べます。変更は NightDeck 内だけに保存されます。"
    )
    SettingsButton("背景設定を開く →", onClick = openBackground)
    SettingsText(
        title = "アプリ一覧を開く・閉じる",
        body = "ホームの壁紙を上にスワイプすると開きます。一覧の先頭で下に引くと閉じます。途中から先頭に戻ったら、指を離してもう一度下に引いてください。下のオレンジ色のタブでも開閉できます。"
    )
    SettingsText(
        title = "アプリを探す",
        body = "FILTER APPS にアプリ名を入力します。候補をタップするか、キーボードの Go で選択中の候補を起動します。[CLR] で検索を解除できます。"
    )
    SettingsText(
        title = "ドックに固定する",
        body = "アプリを長押しして PIN TO DECK を選ぶと、下部に最大${FavoritesStore.MAX_FAVORITES}件まで固定できます。外すときは長押しして UNPIN FROM DECK を選びます。"
    )
    SettingsText(
        title = "お気に入りを使う",
        body = "ホームを左にスワイプすると開きます。+ APPS で一覧を開き、アプリを長押しして ADD TO FAVORITES を選びます。最大${FavoritesStore.MAX_PAGE_FAVORITES}件を登録順に表示します。解除は REMOVE FROM FAVORITES です。ドックと両方に登録でき、片方から外してももう片方には残ります。"
    )
    SettingsText(
        title = "ホームに戻る",
        body = "お気に入りからは右にスワイプします。ホームボタンやホームジェスチャーを使うと、検索やメニューも閉じて最初のページに戻ります。"
    )
    SettingsText(
        title = "ページ切り替えの振動",
        body = "横スワイプでページが切り替わったときに軽く振動します。振動の有無や強さは端末や設定によって異なります。"
    )
}

@Composable
private fun AboutNightDeck() {
    val context = LocalContext.current
    val version by produceState<String?>(initialValue = null, key1 = context) {
        value = withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, 0)
                }
                info.versionName ?: "不明"
            } catch (_: PackageManager.NameNotFoundException) {
                "不明"
            }
        }
    }
    SettingsText(
        title = "NightDeck",
        body = "深夜のオペレーションコンソールをイメージした、ミニマルな Android ランチャー。"
    )
    SettingsText(title = "バージョン", body = version ?: "…")
    SettingsText(title = "パッケージ名", body = context.packageName)
}
