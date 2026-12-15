package com.gadgeski.nightdeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gadgeski.nightdeck.data.AppEntry
import com.gadgeski.nightdeck.data.AppIconCache
import com.gadgeski.nightdeck.data.FavoritesStore
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme

@Composable
internal fun FavoritesPage(
    apps: List<AppEntry>,
    iconCache: AppIconCache,
    iconSize: Dp,
    flashingRowId: String?,
    onTap: (String, AppEntry) -> Unit,
    onLongPress: (String, AppEntry) -> Unit,
    onOpenDrawer: () -> Unit
) {
    val colors = NightDeckTheme.colors
    val type = NightDeckTheme.typography
    val context = LocalContext.current
    val iconPx = with(LocalDensity.current) { iconSize.roundToPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(colors.background.copy(alpha = 0.82f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "FAVORITES  [${apps.size}/${FavoritesStore.MAX_PAGE_FAVORITES}]",
                style = type.sectionHeader.copy(color = colors.accent),
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clickable(onClickLabel = "アプリ一覧を開く", onClick = onOpenDrawer)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(text = "+ APPS", style = type.badge.copy(color = colors.accent))
            }
        }
        if (apps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(
                    text = "「+ APPS」からアプリを長押しして\n「ADD TO FAVORITES」で登録",
                    style = type.appRowLabel.copy(color = colors.textSecondary)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(140.dp),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(apps, key = { it.key }) { app ->
                    val rowId = "app:${app.key}"
                    val flashing = flashingRowId == rowId
                    val icon by produceState(
                        initialValue = iconCache.getCached(app.key),
                        key1 = app.key,
                        key2 = iconPx
                    ) {
                        if (value == null) value = iconCache.loadIcon(context, app, iconPx)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (flashing) colors.text else colors.text.copy(alpha = 0.08f))
                            .combinedClickable(
                                onClick = { onTap(rowId, app) },
                                onLongClickLabel = "アプリの操作メニュー",
                                onLongClick = { onLongPress(rowId, app) }
                            )
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(iconSize)) {
                            icon?.let { Image(bitmap = it, contentDescription = null) }
                        }
                        BasicText(
                            text = app.label,
                            style = type.appRowLabel.copy(
                                color = if (flashing) colors.background else colors.text
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
