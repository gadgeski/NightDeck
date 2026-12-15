package com.gadgeski.nightdeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gadgeski.nightdeck.data.SystemStatus
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme

@Composable
internal fun ConsoleStatusHeader(status: SystemStatus, onSettingsClick: () -> Unit) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {

        val clockShape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .background(colors.background.copy(alpha = 0.72f), clockShape)
                .border(1.dp, colors.text.copy(alpha = 0.24f), clockShape)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            BasicText(
                text = status.timeText,
                style = typography.clock.copy(
                    color = colors.accent,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(
                text = status.dateText,
                style = typography.date.copy(color = colors.textMuted)
            )
        }

        Column(
            modifier = Modifier
                .clickable(onClickLabel = "NightDeckの設定と使い方を開く", onClick = onSettingsClick)
                .heightIn(min = 48.dp),
            horizontalAlignment = Alignment.End
        ) {
            BasicText(
                text = "NIGHTDECK ▾",
                style = typography.brandTag.copy(color = colors.textMuted)
            )
            Spacer(modifier = Modifier.height(6.dp))
            val batPrefix = if (status.isCharging) "CHG" else "BAT"
            val batteryPercent = status.batteryPercent
            val gaugeShape = RoundedCornerShape(3.dp)

            Column(
                modifier = Modifier
                    .width(104.dp)
                    .background(colors.background.copy(alpha = 0.82f), gaugeShape)
                    .border(1.dp, colors.accent, gaugeShape)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                BasicText(
                    text = if (batteryPercent in 0..100) {
                        "$batPrefix $batteryPercent%"
                    } else {
                        "$batPrefix --%"
                    },
                    style = typography.statusMeta.copy(color = colors.text)
                )

                Spacer(modifier = Modifier.height(3.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.hairline)
                ) {
                    if (batteryPercent in 1..100) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(batteryPercent / 100f)
                                .height(3.dp)
                                .background(colors.accent)
                        )
                    }
                }
            }
        }
    }
}
