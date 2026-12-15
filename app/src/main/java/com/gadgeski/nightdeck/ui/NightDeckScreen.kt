package com.gadgeski.nightdeck.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gadgeski.nightdeck.data.AppEntry
import com.gadgeski.nightdeck.data.BackgroundMode
import com.gadgeski.nightdeck.data.AppIconCache
import com.gadgeski.nightdeck.data.FavoritesStore
import com.gadgeski.nightdeck.ui.theme.NightDeckTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing

private val RowHeightDp = 42.dp
private val IconSizeDp = 18.dp
private val TapInvertDuration = 80.milliseconds
private const val PageMinScale = 0.96f
private const val PageMinAlpha = 0.78f

@Composable
fun NightDeckScreen(
    viewModel: NightDeckViewModel,
    backgroundMode: BackgroundMode?,
    listState: LazyListState = rememberLazyListState(),
    homeResetSignal: Int = 0
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var showBackgrounds by remember(homeResetSignal) { mutableStateOf(false) }
    if (showBackgrounds && backgroundMode != null) {
        BackgroundPicker(
            current = backgroundMode,
            onSelect = { mode ->
                showBackgrounds = false
                if (mode != backgroundMode) viewModel.setBackgroundMode(mode)
            },
            onDismiss = { showBackgrounds = false }
        )
    }

    val pagerState = rememberPagerState { 2 }
    val view = LocalView.current
    var swipeOrigin by remember(homeResetSignal) { mutableStateOf<Int?>(null) }

    // 指を離してページの移動が確定したときだけ、短い触覚フィードバックを送る。
    LaunchedEffect(pagerState, view, homeResetSignal) {
        pagerState.interactionSource.interactions.collectLatest { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    if (swipeOrigin == null) swipeOrigin = pagerState.settledPage
                }
                is DragInteraction.Cancel -> swipeOrigin = null
                is DragInteraction.Stop -> {
                    // ドラッグ終了とフリング開始の間を停止と誤認しないようにする。
                    withFrameNanos { }
                    snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                    val origin = swipeOrigin
                    swipeOrigin = null
                    if (origin != null && origin != pagerState.settledPage && view.hasWindowFocus()) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                else -> Unit
            }
        }
    }

    // タップ時の80ms反転表示対象行ID
    var flashingRowId by remember { mutableStateOf<String?>(null) }
    // 0 = 収納、1 = 全開。高さが変わっても同じ開き具合を保つ。
    var isDrawerOpen by remember { mutableStateOf(false) }
    var drawerProgress by remember { mutableFloatStateOf(0f) }
    var drawerHeight by remember { mutableFloatStateOf(1f) }
    var dragStart by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val drawerVisible by remember { derivedStateOf { drawerProgress > 0f || (isDrawerOpen && dragging) } }
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 48.dp.toPx() }
    val velocityThreshold = with(density) { 600.dp.toPx() }

    fun settleDrawer(open: Boolean, velocity: Float = 0f) {
        settling?.cancel()
        dragging = false
        isDrawerOpen = open
        if (!open) {
            focusManager.clearFocus()
            viewModel.clearSearch()
        }
        val target = if (open) 1f else 0f
        val initial = drawerProgress
        if (initial == target) {
            settling = null
            return
        }
        val motion = coroutineScope.launch(start = CoroutineStart.LAZY) {
            animate(
                initialValue = initial,
                targetValue = target,
                initialVelocity = (-velocity / drawerHeight).coerceIn(-4f, 4f),
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = 420f,
                    visibilityThreshold = 0.001f
                )
            ) { value, _ -> drawerProgress = value.coerceIn(0f, 1f) }
            drawerProgress = target
            settling = null
        }
        settling = motion
        motion.start()
    }

    fun startDrawerDrag() {
        settling?.cancel()
        settling = null
        dragStart = drawerProgress
        dragging = true
    }

    fun dragDrawer(delta: Float) {
        if (dragging) {
            drawerProgress = (drawerProgress - delta / drawerHeight).coerceIn(0f, 1f)
        }
    }

    fun finishDrawerDrag(velocity: Float) {
        if (!dragging) return
        val travel = (drawerProgress - dragStart) * drawerHeight
        val open = when {
            velocity < -velocityThreshold -> true
            velocity > velocityThreshold -> false
            travel < -swipeThreshold -> false
            travel > swipeThreshold -> true
            else -> drawerProgress >= 0.5f
        }
        settleDrawer(open, velocity)
    }

    val drawerGestureModifier = Modifier.draggable(
        state = rememberDraggableState { dragDrawer(it) },
        orientation = Orientation.Vertical,
        onDragStarted = { startDrawerDrag() },
        onDragStopped = { velocity -> finishDrawerDrag(velocity) }
    )

    // 指を置いた時点で先頭だった場合だけ、一覧より先に下方向のドラッグを受け取る。
    val pullToClose = Modifier.pointerInput(listState, density, state.menuTargetApp != null) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            if (!isDrawerOpen || dragging || settling != null || state.menuTargetApp != null ||
                listState.canScrollBackward || listState.isScrollInProgress
            ) return@awaitEachGesture

            val slop = viewConfiguration.touchSlop
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var distance = Offset.Zero
            var pulling = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (change.id != down.id || change.isConsumed || !isDrawerOpen ||
                        settling != null
                    ) break

                    // ドロワー自身も移動するため、各フレームの差分から指の軌跡を復元する。
                    val delta = change.positionChange()
                    distance += delta
                    tracker.addPosition(change.uptimeMillis, down.position + distance)
                    if (!change.pressed) {
                        if (pulling && dragging) {
                            change.consume()
                            finishDrawerDrag(tracker.calculateVelocity().y)
                        }
                        break
                    }

                    if (!pulling) {
                        if (abs(distance.y) <= slop && abs(distance.x) <= slop) continue
                        if (distance.y <= abs(distance.x) || distance.y <= slop ||
                            listState.canScrollBackward || listState.isScrollInProgress || dragging
                        ) break
                        pulling = true
                        startDrawerDrag()
                        dragDrawer(distance.y - slop)
                    } else {
                        if (!dragging) break
                        dragDrawer(delta.y)
                    }
                    change.consume()
                }
            } finally {
                // 複数指や入力キャンセルで中途半端な位置に残さない。
                if (pulling && dragging) settleDrawer(true)
            }
        }
    }

    // 戻るキーでランチャーが閉じないように制御
    BackHandler(enabled = true) {
        when {
            state.menuTargetApp != null -> viewModel.closeMenu()
            state.searchQuery.isNotEmpty() -> {
                viewModel.clearSearch()
                focusManager.clearFocus()
            }
            isDrawerOpen || drawerVisible || dragging -> settleDrawer(false)
            pagerState.currentPage != 0 || pagerState.isScrollInProgress -> {
                swipeOrigin = null
                coroutineScope.launch { pagerState.animateScrollToPage(0) }
            }
            else -> {
                // ルート画面では戻るキーを消費してランチャーを維持
                focusManager.clearFocus()
            }
        }
    }

    // HOME は戻るキーと異なり、開閉途中でも一度でドロワーを収納する。
    LaunchedEffect(homeResetSignal) {
        if (homeResetSignal != 0) {
            settleDrawer(false)
            // 一覧が画面にないときも、次回のレイアウトで先頭を表示する。
            listState.requestScrollToItem(0)
            pagerState.requestScrollToPage(0)
        }
    }

    // 検索結果が変わったときも、スクロールのアニメーションは開始しない。
    LaunchedEffect(state.searchQuery) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.requestScrollToItem(0)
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

    val onAppLongPress: (String, AppEntry) -> Unit = { rowId, app ->
        viewModel.selectRow(rowId)
        focusManager.clearFocus()
        viewModel.openMenu(app)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nightDeckBackground(backgroundMode)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 上部ステータスバー（時刻・日付・バッテリー残量）
            ConsoleStatusHeader(status = state.systemStatus) {
                focusManager.clearFocus()
                showBackgrounds = true
            }
            val frameColor = NightDeckTheme.colors.accent

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { drawerHeight = it.height.coerceAtLeast(1).toFloat() }
            ) {

                // ドックとタブはページの外に固定。全開時は一覧だけが入力を受け取る。
                if (!drawerVisible || dragging || settling != null) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            alpha = (1f - drawerProgress * 3f).coerceIn(0f, 1f)
                        },
                        userScrollEnabled = !dragging && !drawerVisible && settling == null &&
                                state.menuTargetApp == null
                    ) { page ->
                        // ページ中心からの距離だけで描画を決め、逆方向の操作にも追従する。
                        Box(
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val distance = abs(
                                    (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                ).coerceIn(0f, 1f)
                                val eased = distance * distance * (3f - 2f * distance)
                                val scale = 1f - (1f - PageMinScale) * eased
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - (1f - PageMinAlpha) * eased
                            }
                        ) {
                            if (page == 0) {
                                Box(Modifier.fillMaxSize().then(drawerGestureModifier)) {
                                    SwipeHint(Modifier.align(Alignment.BottomCenter))
                                }
                            } else {
                                FavoritesPage(
                                    apps = state.pageApps,
                                    iconCache = viewModel.iconCache,
                                    iconSize = IconSizeDp,
                                    flashingRowId = flashingRowId,
                                    onTap = onAppTap,
                                    onLongPress = onAppLongPress,
                                    onOpenDrawer = { settleDrawer(true) }
                                )
                            }
                        }
                    }
                }

                if (drawerVisible) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = (1f - drawerProgress) * size.height
                            }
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
                            onLongPress = onAppLongPress,
                            modifier = Modifier.weight(1f).then(pullToClose)
                        )
                    }
                }

                // 動いている間は再ドラッグを受け付け、全開後は一覧に操作を渡す。
                if (settling != null || dragging) {
                    Box(Modifier.fillMaxSize().then(drawerGestureModifier))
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
                        settleDrawer(!isDrawerOpen)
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
                ConsoleDock(
                    pinnedApps = state.pinnedApps,
                    iconCache = viewModel.iconCache,
                    iconSize = IconSizeDp,
                    selectedRowId = state.selectedRowId,
                    flashingRowId = flashingRowId,
                    onTap = onAppTap,
                    onLongPress = onAppLongPress
                )
            }
        }

        // 長押し時のコンソールアクションメニュー
        val menuApp = state.menuTargetApp
        if (menuApp != null) {
            AppActionOverlay(
                app = menuApp,
                isPinned = menuApp.key in state.pinnedKeySet,
                isPinFull = state.pinnedKeySet.size >= FavoritesStore.MAX_FAVORITES,
                isOnPage = state.pageApps.any { it.key == menuApp.key },
                isPageFull = state.pageApps.size >= FavoritesStore.MAX_PAGE_FAVORITES,
                onTogglePage = { viewModel.togglePageFavorite(menuApp) },
                onTogglePin = { viewModel.toggleFavorite(menuApp) },
                onAppInfo = { viewModel.openAppInfo(menuApp) },
                onUninstall = { viewModel.requestUninstall(menuApp) },
                onDismiss = viewModel::closeMenu
            )
        }
    }
}

@Composable
private fun SwipeHint(modifier: Modifier) {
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
        modifier = modifier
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
            text = "SWIPE UP    /    ← FAVORITES",
            style = NightDeckTheme.typography.badge.copy(
                color = NightDeckTheme.colors.text.copy(alpha = 0.60f),
                fontSize = 11.sp,
                letterSpacing = 2.sp
            )
        )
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
    isOnPage: Boolean,
    isPageFull: Boolean,
    onTogglePage: () -> Unit,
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
                .verticalScroll(rememberScrollState())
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
            val pageEnabled = isOnPage || !isPageFull
            ActionMenuItem(
                label = when {
                    isOnPage -> "[2] REMOVE FROM FAVORITES"
                    isPageFull -> "[2] FAVORITES FULL (${FavoritesStore.MAX_PAGE_FAVORITES})"
                    else -> "[2] ADD TO FAVORITES"
                },
                textColor = if (pageEnabled) colors.accent else colors.textMuted,
                enabled = pageEnabled,
                onClick = onTogglePage
            )
            ActionMenuItem(
                label = "[3] APP INFO",
                textColor = colors.text,
                enabled = true,
                onClick = onAppInfo
            )
            ActionMenuItem(
                label = "[4] UNINSTALL",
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