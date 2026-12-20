# BINGO Android ネイティブ移植計画

Kotlin + Jetpack Compose + Material 3 Expressive(M3E)で、スマホと Android TV の両方に対応するネイティブアプリを作る計画です。今の Web 版(`index.html`)と同じルームで一緒に遊べること(相互接続)を前提にしています。

---

## 1. ゴール

| # | ゴール | 完了の基準 |
|---|---|---|
| G1 | 本物の M3E | Compose Material 3 の Expressive API(`MaterialExpressiveTheme`、`MaterialShapes`、`ButtonGroup`、`FloatingToolbar`、`LoadingIndicator`、波形プログレス、`FlexibleTopAppBar` など)をそのまま使う。CSS で真似ていた部分はすべて公式コンポーネントに置き換える |
| G2 | スマホ・TV 両対応 | 1つの APK(App Bundle)でスマホ、タブレット、Android TV(Google TV)に入る。TV はリモコン(十字キー)だけで全操作できる |
| G3 | Web 互換 | Web のホストに Android から参加でき、Android(スマホ/TV)のホストに Web から参加できる。混在も可 |
| G4 | 機能は同等以上 | オンラインのホスト/参加、オフライン、BGM、効果音、読み上げ、テーマ、QR コードをすべて移植する |

---

## 2. 技術スタック

| 分野 | 採用 | 備考 |
|---|---|---|
| 言語 | Kotlin 2.x(K2) | |
| UI | Jetpack Compose + `androidx.compose.material3`(Expressive API を含む最新版) | Expressive API は版によって `@ExperimentalMaterial3ExpressiveApi` が付く。着手時に最新の安定版/ベータ版を確認して固定する |
| 図形の変形 | `androidx.graphics:graphics-shapes`(`RoundedPolygon` / `Morph`)+ `MaterialShapes` | 抽選玉の形の変化を、本物の M3E の図形変形で作る |
| 色 | Material You の動的カラー(Android 12 以上は壁紙の色)+ 選んだ色からの生成(Web と同じプリセット 8 色) | Web と同じ「標準 / ビビッド / Expressive」の選択肢を用意する |
| TV | Compose(material3 を共通で使う)+ フォーカス制御。TV 専用の部品が必要な所だけ `androidx.tv:tv-material` | TV 向け Material は M3E 未対応なので、見た目は material3 側に揃える |
| 画面構成 | `NavigationSuiteScaffold` / `WindowSizeClass` | スマホ縦、タブレット/横、TV に合わせてレイアウトを切り替える |
| 通信 | WebRTC(`io.getstream:stream-webrtc-android` などの libwebrtc 配布版)+ PeerJS シグナリングを Kotlin で自作(OkHttp WebSocket) | Web と同じ PeerJS サーバー・ルーム ID で接続する(§4) |
| 内部構造 | MVVM + 単方向データフロー、Kotlin Coroutines/Flow、Hilt | |
| 保存 | DataStore(設定・テーマ・カード・抽選履歴) | Web の localStorage に相当 |
| 音 | Media3 ExoPlayer(BGM ファイル再生)、`AudioTrack` で内蔵 BGM を生成(Web の WebAudio シンセを移植)、`SoundPool`(効果音)、`TextToSpeech`(読み上げ) | |
| QR | 表示:ZXing core で生成。読み取り:Google Code Scanner(`play-services-code-scanner`、カメラ権限が要らない) | |
| その他 | `WindowManager` で画面を消さない、`HapticFeedback` / `Vibrator`、App Links | |
| ビルド | Gradle Version Catalog、GitHub Actions(ビルド・テスト・署名付き AAB) | |

---

## 3. 全体の構成

```
bingo_new/
├─ index.html                 … Web 版(GitHub Pages、今のまま)
├─ docs/
│   ├─ ANDROID_PORT_PLAN.md   … この計画
│   └─ PROTOCOL.md            … Web と Android の共通通信仕様(フェーズ0で作る)
└─ android/
    ├─ app/                   … アプリ本体(スマホ・TV 共通 APK、ランチャー登録)
    ├─ core/model/            … BingoCard、Draw、ゲームのルール(純粋な Kotlin)
    ├─ core/protocol/         … メッセージの型と JSON 変換(kotlinx.serialization)
    ├─ core/network/          … PeerJS シグナリング + WebRTC データチャネル
    ├─ core/audio/            … BGM シンセ、ExoPlayer、効果音、TTS
    ├─ core/designsystem/     … M3E テーマ、図形、共通部品
    ├─ core/data/             … DataStore の保存処理
    ├─ feature/home/
    ├─ feature/host/          … 抽選画面(スマホ・TV)
    ├─ feature/play/          … 参加者カード
    ├─ feature/settings/      … テーマ・BGM
    └─ tv/                    … TV 専用のフォーカス制御・レイアウト(必要な分だけ)
```

- 同じリポジトリに置きます。Web と Android の通信仕様(`docs/PROTOCOL.md`)を1か所で管理し、どちらかを変えたら必ずもう一方も確認できるようにするためです。
- `core:model` と `core:protocol` は Android に依存しない作りにして、JVM の単体テストで Web 版とのルールの一致を確かめます。

---

## 4. Web 互換の設計(最重要)

### 4.1 今の Web 版の通信(調査結果)
- PeerJS 1.5.4 で、公開サーバー(`0.peerjs.com`)を使ってシグナリングしている。
- ホストの Peer ID は `m3e-bingo-room-` + 6文字のコード。コードの文字は `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`。
- 参加者は `peer.connect(ID, {reliable:true})` で接続している。データの形式(serialization)を指定していないため、PeerJS 既定の **binary(BinaryPack 形式)** になっている。
- メッセージの種類:
  - ホスト → 参加者:`{t:"sync",drawn:[...]}`、`{t:"draw",n,drawn}`、`{t:"rolling"}`、`{t:"reset"}`
  - 参加者 → ホスト:`{t:"hello",name,pid}`、`{t:"status",pid,reach,bingo}`

### 4.2 方針
1. **フェーズ0で Web 側を先に直す**
   - 参加者の接続を `serialization:"json"` に変える。ホスト側は、接続してきた側が指定した形式を自動で使うので変更不要。
   - すべてのメッセージに `v:1`(プロトコルのバージョン)を付ける。
   - こうしておけば Android 側は JSON を読み書きするだけで済み、BinaryPack の実装が要らない。
2. **古い Web クライアントへの対応**
   - キャッシュが残った古い Web 版は binary で接続してくる。Android ホストは、BinaryPack の読み取りだけを最小限(map / array / int / string)実装して受け入れる。
   - または、データの形式を判別して「ページを再読み込みしてください」と返す。どちらにするかはフェーズ2で決める。
3. **PeerJS シグナリングを Kotlin で実装する**
   - WebSocket で `wss://0.peerjs.com/peerjs?key=peerjs&id=…&token=…` につなぐ。
   - `OPEN` / `OFFER` / `ANSWER` / `CANDIDATE` / `HEARTBEAT` / `ID-TAKEN` / `EXPIRE` などのメッセージを扱う。
   - `OFFER` の payload に含まれる `connectionId`、`label`、`serialization`、`reliable` を、PeerJS と同じ意味で扱う。
   - STUN は PeerJS と同じ既定値(Google STUN)を使う。将来 TURN サーバーを設定できるようにしておく。
4. **相互接続テストの組み合わせ**

   | ホスト \ 参加者 | Web | Android スマホ | Android TV |
   |---|---|---|---|
   | Web | ✓(既存) | 必須 | 任意 |
   | Android スマホ | 必須 | 必須 | 任意 |
   | Android TV | 必須 | 必須 | — |

5. **リンクの共有**
   - Web と同じ `https://chi20253032.github.io/bingo_new/?room=XXXXXX` を使う。アプリが入っていればアプリで開き、入っていなければ Web で開く。
   - アプリで開くには、`https://chi20253032.github.io/.well-known/assetlinks.json` が必要。これはユーザーページ用のリポジトリ `chi20253032.github.io` に置く必要がある(このリポジトリには置けない)。
   - 予備として独自スキーム `bingo://join/XXXXXX` も用意する。
6. **将来の選択肢:** 公開の PeerJS サーバーが不安定な場合に備えて、自前の PeerServer を立てて Web と Android の両方で接続先を切り替えられるようにする。最初の版では公開サーバーを使う。

---

## 5. 画面と M3E コンポーネントの対応

| 画面 | スマホ | TV | 使う M3E 部品 |
|---|---|---|---|
| ホーム | 大きな見出しの上部バー、モード選択リスト | 左右に並んだ大きいフォーカスカード | `LargeFlexibleTopAppBar`、`ListItem`(項目を分けたリスト)、`MaterialShapes` のアイコン枠 |
| ホスト(抽選) | 抽選玉、最近の数字、フローティングツールバー + 抽選ボタン、履歴は下から出るシート | 画面いっぱいの抽選玉、右に履歴ボードと QR コード、リモコンの決定ボタンで抽選 | `HorizontalFloatingToolbar`、`FloatingActionButton`(Large)、`Morph` による形の変化、`LinearWavyProgressIndicator` |
| 参加者カード | 5×5 カード、最新の数字、リーチ/ビンゴの表示 | (任意)大画面カード | `MaterialShapes`(FREE とビンゴ列)、`AssistChip` |
| 参加 | コード入力 + QR 読み取り | コード入力(リモコン用キーボード) | `OutlinedTextField`、`Button`(サイズ違い)、`LoadingIndicator` |
| 設定・テーマ・BGM | 下から出るシート | 右側パネル | `ButtonGroup`(つながったボタン)、`Switch`、`Slider`(M3E)、`ModalBottomSheet` |
| ビンゴ演出 | 全画面の図形 + 紙吹雪 | 同じ | `MaterialShapes.SoftBurst` などの図形変形 |

### TV 固有の要件
- `AndroidManifest` で `android.software.leanback` と `android.hardware.touchscreen` を `required="false"` にする。`LEANBACK_LAUNCHER` 用の intent-filter と、TV ホーム用のバナー(320×180)を用意する。
- フォーカスした部品が分かるように、拡大と枠の M3E 風の表現をそろえる。決定ボタンで抽選、戻るボタンで確認ダイアログを出す。
- 画面の端の安全領域(オーバースキャン)を確保し、離れて見ても読める文字の大きさにする(抽選の数字は画面の高さの約40%)。
- TV の主な役割はホスト(大画面に表示する側)。参加者はスマホや Web から QR コードで参加する流れを標準にする。

---

## 6. 機能の移植チェックリスト

- [ ] 抽選(1〜75、重複なし、暗号学的に安全な乱数 `SecureRandom`)、取り消し、リセット、履歴の保存と復元
- [ ] ルーレット演出、効果音、読み上げ(`TextToSpeech`、日本語)
- [ ] ホストの再起動時に同じコードで復元(コードが使用中なら一定時間やり直す)
- [ ] 参加者:カード生成(列ごとの数字の範囲、中央は FREE)、自動で開く、リーチ/ビンゴ判定(12列)、振動
- [ ] 再接続(参加者の pid を保存して、同じカードで再参加)
- [ ] ホスト側のビンゴ/リーチ一覧(何個目の数字でビンゴしたかを含む)
- [ ] BGM:内蔵3曲(Web のシンセを移植)、端末内の音楽ファイル(`OpenDocument`)、音量、ループ、抽選中に音量を下げる
- [ ] テーマ:動的カラー、選んだ色、スタイル、ライト/ダーク
- [ ] QR コードの表示と読み取り、リンクの共有(Android の共有シート)
- [ ] 抽選中は画面を消さない、横画面・折りたたみ端末への対応
- [ ] アクセシビリティ:TalkBack で数字を読み上げる、十分なコントラスト、文字サイズの拡大に対応

---

## 7. フェーズとマイルストーン

| フェーズ | 内容 | 成果物 | 目安 |
|---|---|---|---|
| 0. 準備 | `docs/PROTOCOL.md` の作成、Web の JSON 化と `v:1` 付与、Android プロジェクトのひな形、CI | 共通仕様、Web 更新、空のアプリがビルドできる | 3〜4日 |
| 1. 中核ロジック | `core:model` / `core:protocol` と単体テスト(Web と同じ判定になることを確認) | テストが通るロジック | 3日 |
| 2. 通信 | PeerJS シグナリングと WebRTC の実装、Web との相互接続(§4.2 の表) | 接続テストを確認する簡易画面 | 7〜10日 |
| 3. スマホ UI | M3E テーマ、ホーム、ホスト、参加、カード、設定 | スマホで遊べる版 | 7〜10日 |
| 4. 音 | BGM シンセの移植、ExoPlayer、効果音、TTS | 音まわりが Web と同等 | 3〜4日 |
| 5. TV | TV 用レイアウト、フォーカス、ランチャー登録、QR 表示 | TV でホストができる | 5〜7日 |
| 6. 仕上げ | App Links、アクセシビリティ、性能(図形変形の描画を60fpsで)、実機テスト | リリース候補 | 4〜5日 |
| 7. 公開 | Play Console(スマホ版と TV 版の審査)、プライバシーポリシー、ストア掲載情報 | 公開 | 3日+審査期間 |

**全体の目安:** 1人で約 6〜8 週間。

---

## 8. リスクと対策

| リスク | 影響 | 対策 |
|---|---|---|
| M3E の API が実験的扱い(Experimental)で、名前や仕様が変わる | ビルドが壊れる、作り直しが要る | ライブラリの版を固定し、M3E の部品は `core:designsystem` 経由でだけ使って影響範囲を閉じ込める |
| PeerJS の通信手順に公式な仕様書がない | 相互接続できない | PeerJS 1.5.x のソースを基準に実装し、実際の通信を記録したデータで再現テストする |
| 公開の PeerJS サーバーの停止や混雑 | オンラインで遊べない | 接続先を設定で変えられるようにし、自前サーバーへの移行手順を用意する |
| NAT 環境で直接接続できない(TURN がない) | 一部のネットワークでつながらない | TURN サーバーを設定できるようにし、接続できないときはエラーの説明を表示する |
| TV ではテキスト入力がしにくい | 参加しにくい | TV はホスト専用を基本にし、参加は QR コードから |
| 古い Web クライアント(binary 形式) | Android ホストに接続できない | BinaryPack の読み取りだけ実装するか、再読み込みを促す(§4.2) |

---

## 9. 着手前に決めること

1. **アプリ ID**(例:`io.github.chi20253032.bingo`)と、アプリ名・アイコン
2. **App Links 用のファイル**(`chi20253032.github.io` リポジトリの用意)を置くか、独自スキームだけにするか
3. **Play ストアで公開するか**、APK を直接配る(GitHub Releases)だけにするか
4. **最低 Android バージョン**(推奨:API 26 / Android 8.0。動的カラーは API 31 以上で有効、それ未満は選んだ色を使う)
5. **TV を参加者としても使えるようにするか**(推奨:最初の版はホストのみ)

---
## 実装状況(2026-12)
全フェーズを実装済み(`android/`、`docs/PROTOCOL.md`、Web 側 v1 メッセージ化)。計画との差分:
モジュールは `:core` / `:app` の2つに集約。compileSdk は 37.2(Compose 1.13 の要件)。
実機・実サーバーでの相互接続テストは未実施。
