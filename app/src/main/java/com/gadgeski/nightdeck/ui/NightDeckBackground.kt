package com.gadgeski.nightdeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gadgeski.nightdeck.data.BackgroundMode
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun Modifier.nightDeckBackground(mode: BackgroundMode?): Modifier {
    val colors = NightDeckTheme.colors
    return when (mode) {
        BackgroundMode.SYSTEM -> this
        // 読み込み中は単色で覆い、保存した背景が決まるまで壁紙を透かさない。
        BackgroundMode.SOLID, null -> background(colors.background)
        BackgroundMode.CONTOUR -> drawWithCache {
            // 画面サイズに合わせて等高線を生成し、描画ごとのパス生成を避ける。
            val unit = size.minDimension
            val fine = Path()
            val major = Path()
            val ridge = Path()
            fun contours(cx: Float, cy: Float, phase: Double) {
                for (index in 0..29) {
                    val path = when {
                        index == 14 -> ridge
                        index % 5 == 0 -> major
                        else -> fine
                    }
                    val radius = unit * (0.052f + index * 0.019f)
                    for (step in 0 until 160) {
                        val t = step * (2.0 * PI / 160)
                        val r = radius * (1.0 + 0.14 * sin(3 * t + phase) +
                                0.065 * cos(5 * t - phase) + 0.025 * sin(9 * t))
                        val x = cx + (r * (cos(t) + 0.33 * sin(t))).toFloat()
                        val y = cy + (r * 0.83 * sin(t)).toFloat()
                        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                }
            }
            contours(size.width * 0.93f, size.height * 0.32f, 0.6)
            contours(size.width * 0.06f, size.height * 0.71f, 2.5)
            val thin = Stroke(width = 0.65.dp.toPx())
            val bold = Stroke(width = 1.dp.toPx())
            onDrawBehind {
                drawRect(colors.background)
                drawPath(fine, colors.text.copy(alpha = 0.10f), style = thin)
                drawPath(major, colors.text.copy(alpha = 0.22f), style = thin)
                drawPath(ridge, colors.accent.copy(alpha = 0.72f), style = bold)
            }
        }
    }
}

@Composable
internal fun BackgroundPicker(
    current: BackgroundMode,
    onSelect: (BackgroundMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NightDeckTheme.colors
    val type = NightDeckTheme.typography
    val shape = RoundedCornerShape(16.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background, shape)
                .border(1.dp, colors.accent, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            BasicText(
                text = "BACKGROUND",
                style = type.menuTitle.copy(color = colors.accent),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            Column(Modifier.selectableGroup()) {
                for (mode in BackgroundMode.entries) {
                    val selected = current == mode
                    val label = when (mode) {
                        BackgroundMode.SYSTEM -> "端末の壁紙"
                        BackgroundMode.CONTOUR -> "NightDeck  /  等高線"
                        BackgroundMode.SOLID -> "単色  /  チャコール"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected, role = Role.RadioButton) { onSelect(mode) }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = if (selected) "●" else "○",
                            style = type.menuItem.copy(color = if (selected) colors.accent else colors.textMuted)
                        )
                        BasicText(text = label, style = type.menuItem.copy(color = colors.text))
                    }
                }
            }
            BasicText(
                text = "端末の壁紙設定は変わりません。",
                style = type.menuSubtitle.copy(color = colors.textSecondary),
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}
