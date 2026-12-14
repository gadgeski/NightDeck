package com.gadgeski.nightdeck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gadgeski.nightdeck.data.AppEntry
import com.gadgeski.nightdeck.data.AppIconCache
import com.gadgeski.nightdeck.data.FavoritesStore
import com.gadgeski.nightdeck.data.SystemStatus
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing

private val RowHeightDp = 42.dp
private val IconSizeDp = 18.dp
private val TapInvertDuration = 80.milliseconds

@Composable
fun NightDeckScreen(
    viewModel: NightDeckViewModel,
    listState: LazyListState = rememberLazyListState()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // タップ時の80ms反転表示対象行ID
    var flashingRowId by remember { mutableStateOf<String?>(null) }
    // アプリドロワーの開閉状態
    var isDrawerOpen by remember { mutableStateOf(false) }
    // ドロワーのスワイプ判定
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 48.dp.toPx() }
    val velocityThreshold = with(density) { 600.dp.toPx() }

    var dragDistance by remember { mutableFloatStateOf(0f) }

    val drawerDragState = rememberDraggableState { delta ->
        dragDistance += delta
    }

    val drawerGestureModifier = Modifier.draggable(
        state = drawerDragState,
        orientation = Orientation.Vertical,
        onDragStarted = {
            dragDistance = 0f
        },
        onDragStopped = { velocity ->
            val shouldOpen =
                velocity < -velocityThreshold ||
                        (velocity <= velocityThreshold && dragDistance < -swipeThreshold)

            val shouldClose =
                velocity > velocityThreshold ||
                        (velocity >= -velocityThreshold && dragDistance > swipeThreshold)

            when {
                !isDrawerOpen && shouldOpen -> {
                    isDrawerOpen = true
                }

                isDrawerOpen && shouldClose -> {
                    focusManager.clearFocus()
                    viewModel.clearSearch()
                    isDrawerOpen = false
                }
            }

            dragDistance = 0f
        }
    )

    // 戻るキーでランチャーが閉じないように制御
    BackHandler(enabled = true) {
        when {
            state.menuTargetApp != null -> viewModel.closeMenu()
            state.searchQuery.isNotEmpty() -> {
                viewModel.clearSearch()
                focusManager.clearFocus()
            }
            isDrawerOpen -> {
                isDrawerOpen = false
                focusManager.clearFocus()
            }
            else -> {
                // ルート画面では戻るキーを消費してランチャーを維持
                focusManager.clearFocus()
            }
        }
    }

    // 検索入力が変わったらリスト先頭へ戻す
    LaunchedEffect(state.searchQuery) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    // 行タップ処理：選択移動 → 80ms反転表示 → アプリ起動
    val onAppTap: (String, AppEntry) -> Unit = remember(viewModel, coroutineScope) {
        { rowId, app ->
            viewModel.selectRow(rowId)
            focusManager.clearFocus()
            coroutineScope.launch {
                flashingRowId = rowId
                delay(TapInvertDuration)
                flashingRowId = null
                viewModel.launchApp(app)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 上部ステータスバー（時刻・日付・バッテリー残量）
            ConsoleStatusHeader(status = state.systemStatus)
            val frameColor = NightDeckTheme.colors.accent

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .then(
                        if (!isDrawerOpen) drawerGestureModifier
                        else Modifier
                    )
            ) {

                // ドロワー収納時のスワイプ案内
                if (!isDrawerOpen) {

                    val arrowOffset = remember { Animatable(0f) }

                    LaunchedEffect(Unit) {
                        repeat(2) {
                            arrowOffset.animateTo(
                                targetValue = -4f,
                                animationSpec = tween(
                                    durationMillis = 900,
                                    easing = FastOutSlowInEasing
                                )
                            )

                            arrowOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = 900,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = "↑",
                            modifier = Modifier.graphicsLayer {
                                translationY = arrowOffset.value.dp.toPx()
                            },
                            style = NightDeckTheme.typography.badge.copy(
                                color = NightDeckTheme.colors.accent,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        BasicText(
                            text = "SWIPE UP",
                            style = NightDeckTheme.typography.badge.copy(
                                color = NightDeckTheme.colors.text.copy(alpha = 0.60f),
                                fontSize = 11.sp,
                                letterSpacing = 2.sp
                            )
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isDrawerOpen,
                    modifier = Modifier.fillMaxSize(),
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(durationMillis = 320)
                    ),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(durationMillis = 260)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 12.dp, end = 12.dp, top = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NightDeckTheme.colors.background.copy(alpha = 0.82f))
                            .drawWithContent {
                                drawContent()

                                val strokeWidth = 2.dp.toPx()
                                val inset = strokeWidth / 2f
                                val frameSize =
                                    Size(size.width - strokeWidth, size.height - strokeWidth)
                                if (frameSize.width <= 0f || frameSize.height <= 0f) return@drawWithContent

                                val radius = 16.dp.toPx() - inset
                                val edgeHeight = 24.dp.toPx().coerceAtMost(size.height / 2f)

                                fun drawFrame() {
                                    drawRoundRect(
                                        color = frameColor,
                                        topLeft = Offset(inset, inset),
                                        size = frameSize,
                                        cornerRadius = CornerRadius(radius, radius),
                                        style = Stroke(width = strokeWidth)
                                    )
                                }

                                clipRect(bottom = edgeHeight) { drawFrame() }
                                clipRect(top = size.height - edgeHeight) { drawFrame() }
                            }
                    ) {

                        // インクリメンタル検索バー
                        ConsoleSearchBar(
                            query = state.searchQuery,
                            onQueryChange = viewModel::onSearchQueryChange,
                            onClear = {
                                viewModel.clearSearch()
                                focusManager.clearFocus()
                            },
                            onSubmit = {
                                val selectedId = state.selectedRowId
                                val selectedApp =
                                    state.filteredApps.firstOrNull { "app:${it.key}" == selectedId }
                                val selectedPin = if (state.searchQuery.isBlank()) {
                                    state.pinnedApps.firstOrNull { "pin:${it.key}" == selectedId }
                                } else {
                                    null
                                }

                                val target =
                                    selectedApp ?: selectedPin ?: state.filteredApps.firstOrNull()
                                if (target != null) {
                                    val rowId =
                                        if (selectedPin != null) "pin:${target.key}" else "app:${target.key}"
                                    onAppTap(rowId, target)
                                }
                            }
                        )

                        HairlineDivider()

                        // アプリ一覧（左側にスプリング＆スクロール慣性付き「▸」カーソルを重ねて描画）
                        AppConsoleList(
                            state = state,
                            listState = listState,
                            iconCache = viewModel.iconCache,
                            flashingRowId = flashingRowId,
                            onTap = onAppTap,
                            onLongPress = { rowId, app ->
                                viewModel.selectRow(rowId)
                                focusManager.clearFocus()
                                viewModel.openMenu(app)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(96.dp)
                    .height(48.dp)
                    .then(drawerGestureModifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = if (isDrawerOpen) {
                            "ドロワーを閉じる"
                        } else {
                            "ドロワーを開く"
                        }
                    ) {
                        focusManager.clearFocus()
                        if (isDrawerOpen) {
                            viewModel.clearSearch()
                        }
                        isDrawerOpen = !isDrawerOpen
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                Spacer(
                    modifier = Modifier
                        .width(72.dp)
                        .height(8.dp)
                        .background(
                            color = frameColor,
                            shape = RoundedCornerShape(
                                bottomStart = 4.dp,
                                bottomEnd = 4.dp
                            )
                        )
                )
            }
            if (state.searchQuery.isBlank() && state.pinnedApps.isNotEmpty()) {
                val colors = NightDeckTheme.colors
                val context = LocalContext.current
                val iconSizePx = with(LocalDensity.current) { IconSizeDp.roundToPx() }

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
                        state.pinnedApps.forEach { app ->
                            key(app.key) {
                                val rowId = "pin:${app.key}"
                                val isSelected = state.selectedRowId == rowId
                                val isFlashing = flashingRowId == rowId
                                val shape = RoundedCornerShape(10.dp)

                                val bitmap by produceState(
                                    initialValue = viewModel.iconCache.getCached(app.key),
                                    key1 = app.key
                                ) {
                                    if (value == null) {
                                        value = viewModel.iconCache.loadIcon(context, app, iconSizePx)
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
                                            onClick = { onAppTap(rowId, app) },
                                            onLongClick = {
                                                viewModel.selectRow(rowId)
                                                focusManager.clearFocus()
                                                viewModel.openMenu(app)
                                            }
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
                                                modifier = Modifier.size(IconSizeDp)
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
        }

        // 長押し時のコンソールアクションメニュー
        val menuApp = state.menuTargetApp
        if (menuApp != null) {
            AppActionOverlay(
                app = menuApp,
                isPinned = menuApp.key in state.pinnedKeySet,
                isPinFull = state.pinnedKeySet.size >= FavoritesStore.MAX_FAVORITES,
                onTogglePin = { viewModel.toggleFavorite(menuApp) },
                onAppInfo = { viewModel.openAppInfo(menuApp) },
                onUninstall = { viewModel.requestUninstall(menuApp) },
                onDismiss = viewModel::closeMenu
            )
        }
    }
}

@Composable
private fun ConsoleStatusHeader(status: SystemStatus) {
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

        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                text = "NIGHTDECK",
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

@Composable
private fun ConsoleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography
    var isSearchFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .background(
                color = colors.text.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp)
            )

            .border(
                width = 1.dp,
                color = if (isSearchFocused) colors.accent else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )

            .heightIn(min = 48.dp)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = typography.searchInput.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { isSearchFocused = it.isFocused },
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = ">",
                        style = typography.searchPrompt.copy(color = colors.accent)
                    )
                    Spacer(modifier = Modifier.width(10.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            BasicText(
                                text = "FILTER APPS...",
                                style = typography.searchPlaceholder.copy(
                                    color = colors.textMuted
                                )
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
        if (query.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "検索をクリア",
                        onClick = onClear
                    ),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "[CLR]",
                    style = typography.badge.copy(color = colors.accent)
                )
            }
        }
    }
}

@Composable
private fun AppConsoleList(
    state: NightDeckUiState,
    listState: LazyListState,
    iconCache: AppIconCache,
    flashingRowId: String?,
    onTap: (String, AppEntry) -> Unit,
    onLongPress: (String, AppEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography
    val density = LocalDensity.current
    val cursorHeightPx = with(density) { RowHeightDp.toPx() }
    val iconSizePx = with(density) { IconSizeDp.roundToPx() }
    val isSearching = state.searchQuery.isNotBlank()

    // 選択中行のビューポート内Y座標を算出（スクロール中も毎フレーム更新）
    val targetCursorY by remember(state.selectedRowId) {
        derivedStateOf {
            val selectedId = state.selectedRowId ?: return@derivedStateOf null
            val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == selectedId }
                ?: return@derivedStateOf null
            itemInfo.offset.toFloat() + (itemInfo.size - cursorHeightPx) / 2f
        }
    }

    // 直近の有効Y座標を保持（画面外に出た際の急激なジャンプを防止）
    var lastValidCursorY by remember { mutableFloatStateOf(0f) }
    if (targetCursorY != null) {
        lastValidCursorY = targetCursorY!!
    }

    // カーソル移動スプリング：
    // ・行選択時は減衰強め＋わずかなオーバーシュートで「吸い付く」感覚（dampingRatio=0.72, stiffness=620）
    // ・スクロール中はわずかに遅れて追従する軽い慣性（dampingRatio=0.86, stiffness=380）
    val animatedCursorY by animateFloatAsState(
        targetValue = lastValidCursorY,
        animationSpec = if (listState.isScrollInProgress) {
            spring(
                dampingRatio = 0.86f,
                stiffness = 380f
            )
        } else {
            spring(
                dampingRatio = 0.72f,
                stiffness = 620f
            )
        },
        label = "cursor_spring_y"
    )

    val cursorAlpha by animateFloatAsState(
        targetValue = if (targetCursorY != null) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "cursor_alpha"
    )

    Box(modifier = modifier.fillMaxWidth()) {
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "INDEXING PACKAGES...",
                    style = typography.emptyState.copy(color = colors.textMuted)
                )
            }
        } else if (state.filteredApps.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "NO MATCHING APPS",
                    style = typography.emptyState.copy(color = colors.textMuted)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
                modifier = Modifier.fillMaxSize()
            ) {

                // 全アプリ（または検索結果）セクション
                item(key = "header_apps", contentType = "header") {
                    SectionHeader(
                        title = if (isSearching) "MATCHES" else "APPS",
                        meta = "${state.filteredApps.size}"
                    )
                }

                itemsIndexed(
                    items = state.filteredApps,
                    key = { _, app -> "app:${app.key}" },
                    contentType = { _, _ -> "app_row" }
                ) { _, app ->
                    val rowId = "app:${app.key}"
                    val isPinned = app.key in state.pinnedKeySet
                    AppListRow(
                        app = app,
                        iconCache = iconCache,
                        iconSizePx = iconSizePx,
                        isSelected = state.selectedRowId == rowId,
                        isFlashing = flashingRowId == rowId,
                        trailingBadge = if (isPinned) "*" else null,
                        onTap = { onTap(rowId, app) },
                        onLongPress = { onLongPress(rowId, app) }
                    )
                }
            }

            // 選択行の左に吸い付く「▸」カーソルオーバーレイ
            Box(
                modifier = Modifier
                    .padding(start = 14.dp)
                    .height(RowHeightDp)
                    .graphicsLayer {
                        translationY = animatedCursorY
                    }
                    .alpha(cursorAlpha),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicText(
                    text = "▸",
                    style = typography.cursor.copy(color = colors.accent)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, meta: String) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 34.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            style = typography.sectionHeader.copy(color = colors.textMuted)
        )
        BasicText(
            text = "[$meta]",
            style = typography.sectionMeta.copy(color = colors.textMuted)
        )
    }
}

@Composable
private fun AppListRow(
    app: AppEntry,
    iconCache: AppIconCache,
    iconSizePx: Int,
    isSelected: Boolean,
    isFlashing: Boolean,
    trailingBadge: String?,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography
    val context = LocalContext.current

    // キャッシュにあれば即座に表示し、なければ非同期でデコード（60fps維持）
    val iconBitmap by produceState(
        initialValue = iconCache.getCached(app.key),
        key1 = app.key
    ) {
        if (value == null) {
            value = iconCache.loadIcon(context, app, iconSizePx)
        }
    }

    // タップ時の80ms反転表示
    val rowBg = if (isFlashing) colors.text else Color.Transparent
    val labelColor = when {
        isFlashing -> colors.background
        isSelected -> colors.text
        else -> colors.textSecondary
    }
    val badgeColor = when {
        isFlashing -> colors.background
        else -> colors.accent
    }
    val labelStyle = if (isSelected || isFlashing) {
        typography.appRowLabelSelected
    } else {
        typography.appRowLabel
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeightDp)
            .background(rowBg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, // デフォルトのリップルを無効化し、80ms反転で手触りを統一
                onClick = onTap,
                onLongClick = onLongPress
            )
            // 左側34dpは「▸」カーソル専用レーン
            .padding(start = 34.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 小さなアプリアイコン（未読み込み時は固定幅の空スペースでレイアウト揺れを防ぐ）
        Box(
            modifier = Modifier.size(IconSizeDp),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = iconBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(IconSizeDp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // アプリ名（等幅テキスト）
        BasicText(
            text = app.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = labelStyle.copy(color = labelColor),
            modifier = Modifier.weight(1f)
        )

        if (trailingBadge != null) {
            Spacer(modifier = Modifier.width(8.dp))
            BasicText(
                text = trailingBadge,
                style = typography.badge.copy(color = badgeColor)
            )
        }
    }
}

/**
 * 長押し時に表示されるフラットなコンソール操作メニュー。
 */
@Composable
private fun AppActionOverlay(
    app: AppEntry,
    isPinned: Boolean,
    isPinFull: Boolean,
    onTogglePin: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NightDeckTheme.colors
    val typography = NightDeckTheme.typography

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(colors.background)
                .border(1.dp, colors.accent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // パネル内タップで閉じないようイベントを消費
                )
                .padding(16.dp)
        ) {
            BasicText(
                text = app.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = typography.menuTitle.copy(color = colors.text)
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(
                text = app.packageName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = typography.menuSubtitle.copy(color = colors.textMuted)
            )

            Spacer(modifier = Modifier.height(14.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(6.dp))

            val pinLabel = when {
                isPinned -> "[1] UNPIN FROM DECK"
                isPinFull -> "[1] PIN TO DECK (FULL 6/6)"
                else -> "[1] PIN TO DECK"
            }
            val pinEnabled = isPinned || !isPinFull

            ActionMenuItem(
                label = pinLabel,
                textColor = if (pinEnabled) colors.accent else colors.textMuted,
                enabled = pinEnabled,
                onClick = onTogglePin
            )
            ActionMenuItem(
                label = "[2] APP INFO",
                textColor = colors.text,
                enabled = true,
                onClick = onAppInfo
            )
            ActionMenuItem(
                label = "[3] UNINSTALL",
                textColor = colors.text,
                enabled = true,
                onClick = onUninstall
            )

            Spacer(modifier = Modifier.height(6.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(6.dp))

            ActionMenuItem(
                label = "[ESC] CANCEL",
                textColor = colors.textMuted,
                enabled = true,
                onClick = onDismiss
            )
        }
    }
}

@Composable
private fun ActionMenuItem(
    label: String,
    textColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val typography = NightDeckTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = label,
            style = typography.menuItem.copy(color = textColor)
        )
    }
}

@Composable
private fun HairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(NightDeckTheme.colors.hairline)
    )
}