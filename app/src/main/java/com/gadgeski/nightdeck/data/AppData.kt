package com.gadgeski.nightdeck.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.os.BatteryManager
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

// DataStoreのシングルトン定義
private val Context.nightDeckDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nightdeck_preferences"
)

enum class BackgroundMode(val id: String) {
    SYSTEM("system"), CONTOUR("contour"), SOLID("solid")
}

internal class BackgroundStore(context: Context) {
    private val store = context.nightDeckDataStore
    private val key = stringPreferencesKey("background_mode")

    val mode: Flow<BackgroundMode> = store.data.map { prefs ->
        BackgroundMode.entries.firstOrNull { it.id == prefs[key] } ?: BackgroundMode.SYSTEM
    }.retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt == 0L) emit(BackgroundMode.SYSTEM)
        delay((attempt + 1).coerceAtMost(30L).seconds)
        true
    }

    suspend fun save(mode: BackgroundMode) {
        store.edit { it[key] = mode.id }
    }
}

/**
 * インストール済みアプリ1件を表すイミュータブルなモデル。
 * Composeのスキップ最適化のため @Immutable を付与。
 */
@Immutable
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val normalizedLabel: String
) {
    /** 一意識別子（同一パッケージに複数ランチャーActivityがある場合にも対応） */
    val key: String get() = "$packageName/$activityName"
}

/**
 * 上部コンソールヘッダー用のシステムステータスモデル。
 */
@Immutable
data class SystemStatus(
    val timeText: String,
    val dateText: String,
    val batteryPercent: Int,
    val isCharging: Boolean
)

/** ドックと横ページの登録順を別々のキーに保存する。 */
class FavoritesStore(private val context: Context) {
    companion object {
        const val MAX_FAVORITES = 6
        const val MAX_PAGE_FAVORITES = 24
        private val KEY_PINNED_APPS = stringPreferencesKey("pinned_app_keys")
        private val KEY_PAGE_APPS = stringPreferencesKey("favorite_page_keys")
        private const val DELIMITER = "\n"
    }

    private fun decode(raw: String?): List<String> =
        raw.orEmpty().split(DELIMITER).filter { it.isNotBlank() }.distinct()

    private fun keysFlow(key: Preferences.Key<String>, limit: Int): Flow<List<String>> =
        context.nightDeckDataStore.data.map { prefs -> decode(prefs[key]).take(limit) }

    val pinnedKeysFlow = keysFlow(KEY_PINNED_APPS, MAX_FAVORITES)
    val pageKeysFlow = keysFlow(KEY_PAGE_APPS, MAX_PAGE_FAVORITES)

    suspend fun toggleFavorite(appKey: String): Boolean =
        toggle(KEY_PINNED_APPS, appKey, MAX_FAVORITES)

    suspend fun togglePageFavorite(appKey: String): Boolean =
        toggle(KEY_PAGE_APPS, appKey, MAX_PAGE_FAVORITES)

    private suspend fun toggle(key: Preferences.Key<String>, appKey: String, limit: Int): Boolean {
        var changed = false
        context.nightDeckDataStore.edit { prefs ->
            val current = decode(prefs[key]).toMutableList()
            if (!current.remove(appKey)) {
                if (current.size >= limit) return@edit
                current.add(appKey)
            }
            prefs[key] = current.joinToString(DELIMITER)
            changed = true
        }
        return changed
    }

    suspend fun pruneMissing(validKeys: Set<String>) {
        // 一覧取得の一時的な空結果で両方の登録が消えるのを防ぐ。
        if (validKeys.isEmpty()) return
        context.nightDeckDataStore.edit { prefs ->
            for (key in listOf(KEY_PINNED_APPS, KEY_PAGE_APPS)) {
                val current = decode(prefs[key])
                val filtered = current.filter { it in validKeys }
                if (filtered.size != current.size) prefs[key] = filtered.joinToString(DELIMITER)
            }
        }
    }
}

/**
 * アプリアイコンの非同期読み込みとメモリキャッシュ（LruCache）を管理するクラス。
 * メインスレッドでのデコードを避け、200個以上のアプリでも60fpsを維持する。
 */
class AppIconCache(maxEntries: Int = 300) {

    private val cache = object : LruCache<String, ImageBitmap>(maxEntries) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = 1
    }

    /** 同期キャッシュ参照（Compose描画時のちらつき防止） */
    fun getCached(key: String): ImageBitmap? = cache.get(key)

    /**
     * キャッシュになければ Dispatchers.IO 上でアイコンを読み込み、
     * 指定ピクセルサイズに縮小してメモリキャッシュへ格納する。
     */
    suspend fun loadIcon(
        context: Context,
        entry: AppEntry,
        sizePx: Int
    ): ImageBitmap? {
        cache.get(entry.key)?.let { return it }

        return withContext(Dispatchers.IO) {
            cache.get(entry.key)?.let { return@withContext it }

            try {
                val pm = context.packageManager
                val component = ComponentName(entry.packageName, entry.activityName)
                val drawable = pm.getActivityIcon(component)

                val safeSize = sizePx.coerceAtLeast(16)
                val bitmap = createBitmap(safeSize, safeSize)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, safeSize, safeSize)
                drawable.draw(canvas)

                val imageBitmap = bitmap.asImageBitmap()
                cache.put(entry.key, imageBitmap)
                imageBitmap
            } catch (_: Exception) {
                null
            }
        }
    }

    /** パッケージ更新・削除時にキャッシュを破棄する */
    fun clear() {
        cache.evictAll()
    }
}

/**
 * インストール済みアプリの取得と、インストール/削除イベントの監視を担当するリポジトリ。
 */
class AppRepository(private val context: Context) {

    /**
     * ランチャー起動可能な全アプリを非同期で取得し、ラベル順にソートして返す。
     * AndroidManifestの <queries> に基づいて取得される。
     */
    suspend fun loadInstalledApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val selfPackage = context.packageName
        val seenKeys = HashSet<String>(resolveInfos.size)

        resolveInfos.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val pkg = activityInfo.packageName ?: return@mapNotNull null
            if (pkg == selfPackage) return@mapNotNull null

            val act = activityInfo.name ?: return@mapNotNull null
            val key = "$pkg/$act"
            if (!seenKeys.add(key)) return@mapNotNull null

            val label = info.loadLabel(pm).toString().trim().ifEmpty { pkg }
            AppEntry(
                packageName = pkg,
                activityName = act,
                label = label,
                normalizedLabel = label.lowercase(Locale.ROOT)
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /**
     * アプリのインストール・削除・更新・有効/無効化を検知してイベントを流すFlow。
     */
    fun observePackageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(Unit)
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // 既に解除済みの場合は無視
            }
        }
    }
}

/**
 * 時刻・日付・バッテリー残量をイベント駆動（ポーリングなし）で監視するFlow。
 */
fun observeSystemStatus(context: Context): Flow<SystemStatus> = callbackFlow {
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd EEE", Locale.US)

    fun readBattery(batteryIntent: Intent?): Pair<Int, Boolean> {
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        return percent to charging
    }

    fun buildStatus(batteryIntent: Intent?): SystemStatus {
        val now = ZonedDateTime.now()
        val (percent, charging) = readBattery(batteryIntent)
        return SystemStatus(
            timeText = now.format(timeFormatter),
            dateText = now.format(dateFormatter).uppercase(Locale.US),
            batteryPercent = percent,
            isCharging = charging
        )
    }

    // 初回値（スティッキーブロードキャストから現在のバッテリー状態を取得）
    var lastBatteryIntent: Intent? = ContextCompat.registerReceiver(
        context,
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_EXPORTED
    )
    trySend(buildStatus(lastBatteryIntent))

    val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                lastBatteryIntent = intent
            }
            trySend(buildStatus(lastBatteryIntent))
        }
    }

    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_TIME_TICK)
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
        addAction(Intent.ACTION_BATTERY_CHANGED)
    }

    ContextCompat.registerReceiver(
        context,
        receiver,
        filter,
        ContextCompat.RECEIVER_EXPORTED
    )

    awaitClose {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
            // 既に解除済みの場合は無視
        }
    }
}