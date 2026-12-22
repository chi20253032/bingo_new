# M3E ビンゴ — Android ネイティブ版

Kotlin + Jetpack Compose + Material 3 Expressive(material3 1.5)。スマホ/タブレット/Android TV 対応。
Web 版(https://chi20253032.github.io/bingo_new/)とプロトコル互換で、混在して遊べます(仕様: `../docs/PROTOCOL.md`)。

## 構成
- `:core` — 純 Kotlin(JVM)。ビンゴ規則、ルームコード、プロトコル v1、BinaryPack、PeerJS シグナリング。単体テストあり。
- `:app` — Android アプリ。PeerJS サーバー(0.peerjs.com)へ OkHttp WebSocket、WebRTC DataChannel(stream-webrtc-android)。
  M3E: MaterialExpressiveTheme / MotionScheme.expressive / MaterialShapes モーフ / LargeFlexibleTopAppBar /
  HorizontalFloatingToolbar / 接続 ToggleButton / SegmentedListItem / LoadingIndicator / Wavy progress。
  BGM(内蔵シンセ6曲・端末内音楽ファイル)、効果音、読み上げ、QR 表示/読み取り、ディープリンク。
  TV: D-pad フォーカス、横長レイアウト、決定/再生ボタンで抽選、LEANBACK_LAUNCHER。

## ビルド
```
cd android && ./gradlew :core:test :app:assembleDebug
```
要: JDK 21、Android SDK platform 37.2。CI(`.github/workflows/android.yml`)が APK を成果物として出力します。

## 注意
- `https://chi20253032.github.io/bingo_new/?room=XXXX` の App Links 検証には
  `chi20253032.github.io` リポジトリのルートに `/.well-known/assetlinks.json` が必要(未設置でも `bingo://join/CODE` は動作)。
- 署名: 環境変数 `BINGO_KEYSTORE`(ファイル)と `BINGO_KEYSTORE_PASSWORD` があれば正式な鍵で、なければそのマシンの debug 鍵で署名する。
  CI の debug 鍵は毎回変わるため、Secrets に `BINGO_KEYSTORE_B64` / `BINGO_KEYSTORE_PASSWORD` を登録しないと、APK 同士の上書き更新はできない。
- リリース(鍵をGitHubに置かない方法): 手元で署名したAPKだけを足したコミットを作業用ブランチに置き、「Run workflow」で `release_tag` と `signed_apk` を指定する。
  指紋が `docs/assetlinks.json` と一致するときだけ公開される。公開後、そのコミットは取り除く。
- 相互接続テスト: debug ビルドは `--es peerServer 10.0.2.2:9100` を付けて起動するとローカルの PeerServer を使う。
