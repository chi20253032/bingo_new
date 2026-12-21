# BINGO 通信プロトコル v1(Web / Android 共通)

Web 版(`index.html`)と Android 版(`android/`)は、この仕様で相互に接続します。どちらかを変えるときは、必ずこのファイルも更新してください。

## 1. 接続の仕組み

| 項目 | 値 |
|---|---|
| トランスポート | WebRTC DataChannel(PeerJS 1.5 互換) |
| シグナリング | PeerJS サーバー `wss://0.peerjs.com:443/peerjs?key=peerjs&id=<ID>&token=<乱数>` |
| ICE サーバー | `stun:stun.l.google.com:19302`、`turn:eu-0.turn.peerjs.com:3478` / `turn:us-0.turn.peerjs.com:3478`(user `peerjs` / pass `peerjsp`)。PeerJS の既定値と同じ |
| ホストの Peer ID | `m3e-bingo-room-` + ルームコード |
| ルームコード | 6文字。使う文字は `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` |
| 参加者の Peer ID | ランダム(PeerJS が自動で付ける ID、または UUID) |
| 接続の向き | 参加者がホストへ OFFER を送る(ホストは受ける側) |
| データ形式 | v1 では `json`(UTF-8 の JSON 文字列を1メッセージずつ送る)。ホストは、古い Web クライアントが使う `binary`(BinaryPack)も受け付けること |
| 接続のメタデータ | `{"app":"m3e-bingo","v":1}` |
| 参加リンク | `https://chi20253032.github.io/bingo_new/?room=<コード>`(Android は App Links / `bingo://join/<コード>` でも開ける) |

### PeerJS シグナリングで使うメッセージ(Android の実装に必要な分)
- サーバー → クライアント:`OPEN`、`ID-TAKEN`、`INVALID-KEY`、`ERROR`、`OFFER`、`ANSWER`、`CANDIDATE`、`LEAVE`、`EXPIRE`(送り先がいない場合)
- クライアント → サーバー:`HEARTBEAT`(5秒ごと)、`OFFER`、`ANSWER`、`CANDIDATE`、`LEAVE`
- `OFFER` の payload:`{sdp:{type,sdp}, type:"data", connectionId, label, reliable, serialization, metadata, browser}`
- `ANSWER` の payload:`{sdp:{type,sdp}, type:"data", connectionId, browser}`
- `CANDIDATE` の payload:`{candidate:{candidate,sdpMid,sdpMLineIndex}, type:"data", connectionId}`
- DataChannel のラベルは OFFER の `label`(PeerJS では `connectionId` と同じ `dc_…`)

## 2. アプリのメッセージ

すべてのメッセージは JSON オブジェクトで、`v`(プロトコルのバージョン。この章は 1、最新は下の v2)と `t`(種類)を持ちます。`v` がないものは v0(以前の Web 版)として扱い、同じように解釈します。

### ホスト → 参加者
| t | フィールド | 送るタイミング |
|---|---|---|
| `sync` | `drawn: number[]` | 接続した直後、取り消しをしたとき |
| `rolling` | — | 抽選の演出を始めたとき |
| `draw` | `n: number`、`drawn: number[]` | 数字が決まったとき |
| `reset` | — | ゲームをリセットしたとき(参加者は新しいカードを作る) |

### 参加者 → ホスト
| t | フィールド | 送るタイミング |
|---|---|---|
| `hello` | `name: string`(最大20文字)、`pid: string`(端末ごとの固定 ID)、`client?: "web"\|"android"\|"tv"` | 接続した直後 |
| `status` | `pid`、`reach: number`、`bingo: number` | 判定が変わるたび(sync/draw/reset を受け取った後) |

## 3. ゲームのルール(両方の実装で同じにすること)
- 数字は 1〜75。列の範囲は B 1–15 / I 16–30 / N 31–45 / G 46–60 / O 61–75。
- カードは5×5で、各列の範囲から重複なしで5個選ぶ。中央(index 12)は FREE(値 0)。
- カードの数字は行ごとの順(row-major)で25個の配列として保存する。
- 当たり判定の列は12本(横5、縦5、斜め2)。5マスすべて開いたらビンゴ、4マス開いたらリーチ。
- 参加者は、カード・pid・抽選済みの数字を、ルームコードごとに保存する(再接続したときに同じカードを使う)。
- ホストは、ビンゴ/リーチの一覧を `pid` ごとに管理し、`bingo` が増えたときに何個目の数字だったかを記録する。

---

# プロトコル v2

`v: 2`。v1 と同じ接続方法で、メッセージを追加しただけ。**知らない `t` は無視する**ので、v1 と v2 は混在できる。
v2 のホストかどうかは、接続直後に `rules` が届くかどうかで判断する。

### ホスト → 参加者・画面
| t | フィールド | 説明 |
|---|---|---|
| `rules` | `game`、`pattern`、`cards`(1–4)、`max`(75/50/30)、`prizes`(個数) | 接続直後の `sync` の前と、新しいゲームの開始時(続けて v1 向けの `reset` も送る)。`game` が変わったら新しいカードを作る |
| `cards` | `game`、`cards: number[][]` | ホストに登録済みのカードと違うとき、正しいほうを返す |
| `prize` | `rank`、`prize`(なければ空文字) | ビンゴした本人だけに送る |
| `name` | `name` | ホストが名前を変えた |
| `kick` | — | 退出させられた。再接続しない |
| `roster` | `list: {name,bingo,reach,at,rank,prize}[]`、`prizes: string[]` | 画面だけに送る |
| `react` | `e`、`name` | 画面だけに送る |

### 参加者・画面 → ホスト
| t | フィールド | 説明 |
|---|---|---|
| `hello` | v1 に加えて `role: "player"\|"display"` | `display` は参加者に数えない |
| `cards` | `game`、`cards: number[][]` | `rules` を受け取ったら毎回送る。ホストは**そのゲームで最初に届いたもの**だけを採用する |
| `react` | `e`(👏🎉😆😭🔥🙏 のどれか) | 0.4秒に1回まで |

### 判定(`rules.js` と `Rules.kt`)
- 判定はホストが、登録されたカードと抽選済みの数字から毎回計算し直す。v2 の参加者の `status` は使わない。
- カードを登録しない v1 の参加者は、標準ルール(1列・1枚・1–75)のときだけ自己申告を採用する。
- 順位は「何個目でビンゴしたか」→「参加した順」。途中参加の人は、登録した時点より前にビンゴしたことにはならない。
- 列の範囲は `max / 5` 個ずつ(1–30 なら B は 1–6)。
- 2つの実装は `docs/test-vectors.json`(`tools/make-vectors.js` で生成)で照合する。
- `pid` は他の参加者に送らない(なりすまし防止)。退出させた人も、端末の保存データを消せば別人として入り直せる。

### 接続
- 12秒つながらなければ、直接 → 中継(TURN)のみ → 直接… と切り替えて試し続ける。
