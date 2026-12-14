package com.gadgeski.nightdeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gadgeski.nightdeck.data.AppEntry
import com.gadgeski.nightdeck.data.AppIconCache
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme

@Composable
internal fun ConsoleDock(
    pinnedApps: List<AppEntry>,
    iconCache: AppIconCache,
    iconSize: Dp,
    selectedRowId: String?,
    flashingRowId: String?,
    onTap: (String, AppEntry) -> Unit,
    onLongPress: (String, AppEntry) -> Unit
) {
    val colors = NightDeckTheme.colors
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { iconSize.roundToPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(
                color = colors.background.copy(alpha = 0.82f),
                shape = RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            pinnedApps.forEach { app ->
                key(app.key) {
                    val rowId = "pin:${app.key}"
                    val isSelected = selectedRowId == rowId
                    val isFlashing = flashingRowId == rowId
                    val shape = RoundedCornerShape(10.dp)

                    val bitmap by produceState(
                        initialValue = iconCache.getCached(app.key),
                        key1 = app.key
                    ) {
                        if (value == null) {
                            value = iconCache.loadIcon(context, app, iconSizePx)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(shape)
                            .background(
                                if (isFlashing) colors.text else Color.Transparent
                            )
                            .combinedClickable(
                                onClick = { onTap(rowId, app) },
                                onLongClick = { onLongPress(rowId, app) }
                            )
                            .semantics { contentDescription = app.label },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(colors.text.copy(alpha = 0.08f), shape)
                                .then(
                                    if (isSelected) Modifier.border(1.dp, colors.accent, shape)
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val icon = bitmap
                            if (icon != null) {
                                Image(
                                    bitmap = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(iconSize)
                                )
                            } else {
                                BasicText(
                                    text = app.label.take(1),
                                    style = NightDeckTheme.typography.badge.copy(
                                        color = if (isFlashing) colors.background else colors.text
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
