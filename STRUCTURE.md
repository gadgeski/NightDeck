# NightDeck のプロジェクト構成

NightDeck は Android アプリモジュール `:app` を中心に構成されています。画面の入口は `MainActivity.kt`、ホーム画面とドロワーの描画は `NightDeckScreen.kt` です。

[使い方](README.md) · [開発ルール](AGENTS.md) · [開発計画](ROADMAP.md)

## 機能から実装を探す

本体の Kotlin ソースは `app/src/main/java/com/gadgeski/nightdeck/` にあります。以下のパスはこのディレクトリを基準にしています。

| 変更したい内容                           | 最初に読む場所                                                                                                      | 一緒に確認する箇所                                                             |
| ---------------------------------------- | ------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| 起動、システムバー、ホーム再押下         | [MainActivity.kt](app/src/main/java/com/gadgeski/nightdeck/MainActivity.kt)                                         | `onCreate`、`onNewIntent`、`resetConsole()`、`homeResetSignal`、`settleDrawer(false)`、`listState.requestScrollToItem(0)`            |
| ドロワーの開閉、戻る操作、ドックの位置   | [ui/NightDeckScreen.kt](app/src/main/java/com/gadgeski/nightdeck/ui/NightDeckScreen.kt) の `NightDeckScreen`        | `BackHandler`、ジェスチャーを受ける領域、検索欄のフォーカス                    |
| 設定メニュー・使い方・アプリ情報 | [ui/NightDeckSettings.kt](app/src/main/java/com/gadgeski/nightdeck/ui/NightDeckSettings.kt) | `ConsoleStatusHeader` の `onSettingsClick`、`NightDeckScreen` の `showSettings`、`UserGuide`、`AboutNightDeck` |
| 背景の描画と選択 | [ui/NightDeckBackground.kt](app/src/main/java/com/gadgeski/nightdeck/ui/NightDeckBackground.kt) | `NightDeckSettings`、`BackgroundPicker`、`MainActivity` の `FLAG_SHOW_WALLPAPER` |
| 背景の保存 | `data/AppData.kt` の `BackgroundStore` | `background_mode`、`NightDeckViewModel.backgroundMode`。アプリ一覧とは独立して購読 |
| 時計、日付、充電表示                     | [ui/ConsoleStatusHeader.kt](app/src/main/java/com/gadgeski/nightdeck/ui/ConsoleStatusHeader.kt)                     | `SystemStatus`、`NightDeckTheme.typography`                                    |
| 検索、クリア、Go キー                    | [ui/ConsoleSearchBar.kt](app/src/main/java/com/gadgeski/nightdeck/ui/ConsoleSearchBar.kt) と呼び出し側の `onSubmit` | `searchQuery`、`filteredApps`、`selectedRowId`                                 |
| 一覧、カーソル、起動時の反転             | `AppConsoleList`、`SectionHeader`、`AppListRow`                                                                     | `LazyListState`、行のキー、`onAppTap`                                          |
| 横ページとお気に入りの起動 | [ui/FavoritesPage.kt](app/src/main/java/com/gadgeski/nightdeck/ui/FavoritesPage.kt) と `NightDeckScreen` | `HorizontalPager`、`pageApps`、`onAppTap`、`onAppLongPress` |
| お気に入りページの登録と解除 | `AppActionOverlay`、`NightDeckViewModel`、`FavoritesStore` | `togglePageFavorite`、`pageKeysFlow`、`favorite_page_keys`（最大24件）。ドックの `pinned_app_keys` と別に保存 |
| 下部ドックの表示と操作                   | [ui/ConsoleDock.kt](app/src/main/java/com/gadgeski/nightdeck/ui/ConsoleDock.kt)                                     | `pinnedApps`、`selectedRowId`、`flashingRowId`、`onAppTap`、`onAppLongPress`   |
| ピン留め、解除、長押しメニュー           | `NightDeckScreen`、`AppActionOverlay`、`ActionMenuItem`                                                             | `pinnedApps`、`pinnedKeySet`、`toggleFavorite`、`FavoritesStore.MAX_FAVORITES` |
| 画面状態の更新、アプリ起動、メニュー操作 | [ui/NightDeckViewModel.kt](app/src/main/java/com/gadgeski/nightdeck/ui/NightDeckViewModel.kt)                       | 画面が購読する `uiState` と各イベントの呼び出し元                              |
| アプリ情報、アイコン、ピン留めの保存     | [data/AppData.kt](app/src/main/java/com/gadgeski/nightdeck/data/AppData.kt)                                         | `AppEntry`、`AppIconCache`、`FavoritesStore`、`SystemStatus` をシンボル検索    |

表で関数名だけを挙げた Composable は `ui/NightDeckScreen.kt` 内にあります。データ層を調べる際は、クラス名とファイル名が一致しない場合もあるため、定義へのジャンプを使います。

## テーマ

| ファイル                                                                        | 役割                                                                           |
| ------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| [ui/theme/Color.kt](app/src/main/java/com/gadgeski/nightdeck/ui/theme/Color.kt) | `NightDeckColors` と既定の配色。文字、区切り線、オーバーレイの濃さもここで定義 |
| [ui/theme/Theme.kt](app/src/main/java/com/gadgeski/nightdeck/ui/theme/Theme.kt) | `NightDeckTheme` を通して配色と文字スタイルを各 Composable に提供              |
| [ui/theme/Type.kt](app/src/main/java/com/gadgeski/nightdeck/ui/theme/Type.kt)   | 時計、検索欄、アプリ名などの文字スタイルを確認する入口                         |

画面のアクセント色を調べるときは、`MainActivity.kt` から `NightDeckTheme(colors = …)` に渡す値も確認します。アンバーは呼び出し側で上書きできます。

## Android の設定とリソース

以下は `app/src/main/` からの相対パスです。

| パス                                                          | 内容                                                                                |
| ------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| `AndroidManifest.xml`                                         | Activity、ホームアプリの Intent フィルタ、権限、テーマの指定                        |
| `res/values/`                                                 | `colors.xml`、`strings.xml`、`themes.xml`。壁紙の透過設定は適用中のテーマからたどる |
| `res/drawable/`、`res/mipmap-*/`、`ic_launcher-playstore.png` | ランチャーアイコンの前景・背景、形状・解像度別の素材、ストア向け画像                |
| `res/xml/`                                                    | `backup_rules.xml`、`data_extraction_rules.xml`                                     |
| `keepRules/rules.keep`                                        | 保持ルール。適用条件はビルド設定と合わせて確認                                      |

## ビルドとテスト

以下はリポジトリのルートからの相対パスです。

| パス                                                                         | 内容                                                         |
| ---------------------------------------------------------------------------- | ------------------------------------------------------------ |
| `settings.gradle.kts`、`build.gradle.kts`                                    | モジュール構成、リポジトリ、プロジェクト共通のプラグイン設定 |
| `app/build.gradle.kts`                                                       | Android SDK、ビルド種別、依存関係、テスト設定                |
| `gradle/libs.versions.toml`                                                  | ライブラリとプラグインのバージョンカタログ                   |
| `gradlew`、`gradlew.bat`、`gradle/wrapper/`                                  | Gradle Wrapper の起動スクリプト、JAR、設定                   |
| `gradle.properties`、`gradle/gradle-daemon-jvm.properties`                   | Gradle とデーモン用 JVM の設定                               |
| `local.properties`                                                           | 開発端末固有の設定。ローカルで管理                           |
| `app/src/test/java/com/gadgeski/nightdeck/ExampleUnitTest.kt`                | ローカル単体テスト                                           |
| `app/src/androidTest/java/com/gadgeski/nightdeck/ExampleInstrumentedTest.kt` | 端末またはエミュレータ上のテスト                             |

テストの対象範囲は各ファイルのアサーションから確認します。実行手順は [AGENTS.md](AGENTS.md) を参照してください。
