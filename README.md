# GoAI (囲碁棋譜解析+OGS)

日本語 | [English](README.en.md) | [한국어](README.ko.md) | [简体中文](README.zh.md) | [繁體中文](README.zh-Hant.md)

無料・オープンソースの囲碁アプリ (Android / Kotlin / Jetpack Compose)。5路から21路まで (5・7・9・13・19・21路) の盤に対応。
AI には [KataGo](https://github.com/lightvector/KataGo) を使い、端末上 (CPU, Eigen バックエンド) だけで動作します。
[online-go.com](https://online-go.com) (OGS) で人と対局することもできます (OGS の公式アプリではありません)。
画面は日本語・英語・韓国語・中国語 (簡体字・繁体字) に対応しています。

## 機能
画面構成 (下部のボタン、左上のメニュー、読み筋カード、形勢グラフ付きの樹形図、過去の棋譜) は
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI) に合わせています。

- 検討: 黒白どちらの石も自由に置ける。メニューの「黒番を持って対局」「白番を持って対局」で、今の局面から KataGo と対局
- 解析: 候補手を盤上と読み筋カードに表示。カードには初手と読んだ先の形勢 (勝率・目数) を出し、
  タップすると解析を止めて、読み筋を色付きの分岐として盤上に番号付きで展開する。
  解析を止めると盤上の候補手は2秒かけて半透明になる。石が取られた後に同じ点へ打った手は、新聞の棋譜と同じく盤の外に書く
- この局面から全て解析: 本譜の最後まで1手ずつ決まった時間 (設定のスライダー) だけ解析して形勢グラフを作る
- 形勢グラフ付きの樹形図 (分岐)。勝率の棒グラフ (中央から上下の端へ濃くなる) に、目数の折れ線 (赤、20 目で振り切れ) を重ねる。本譜ボタンで本譜に戻る
- メニュー: 新規盤面、1手削除、元に戻す (何段階でも)、分岐を削除、終局判定、パスなど。盤を最大化することもできる
- 対局者名をタップすると名前を編集できる。棋譜に持ち時間があれば消費時間と残り時間を出す
- 画像から局面を読み込む: 盤の写真・スクリーンショット・カメラから石の並びを読み取る (端末の中で処理)。ほかのアプリから画像を「共有」してもよい。手番とコミを選び、アゲハマの差は石の数と手番から推定した値を直せる
- 過去の棋譜: 着手のたびに自動保存。検索・削除 (24時間はゴミ箱から戻せる)。
  SGF を ZIP にまとめてエクスポート。インポートは SGF・圧縮ファイル (ZIP・tar.gz・tar.bz2)・フォルダ (サブフォルダも) から。
  クリップボードの SGF の読み込み、SGF の共有・コピー。ほかのアプリから共有された SGF や、棋譜のページの URL も開ける
- 設定: 盤の大きさ (5〜21路)、石の置き方 (シングルタップ / ダブルタップ (1回目は半透明の石を出す) / 指の上に半透明の石を出してドラッグ / タップして決定)、
  置石 (0〜9 子)、コミ、ネットワーク (強い / 速い)、自動解析時の思考時間 (AI は常に最善手を打ち、強さは思考時間で変わる。全て解析の1手あたりの時間も兼ねる)
- ルール: 日本ルール / 中国ルール / AGA ルール。盤の左下のルールをタップして選ぶ
- 終局時は KataGo が死活を判定し、死に石と地を表示
- OGS で対局: メニューの「OGSで対局」で OGS の自動マッチングで人と対局する。
  ログインしていなければ OGS のログイン画面 (WebView。パスワードはアプリを通らない) を開く。
  マッチング待ちのポップアップとメニューの「OGS の対局条件」で、盤の大きさ・速さ・持ち時間の方式・ルール (こだわらない も可)・置き碁・相手の棋力の幅を変えられる。
  対局者の国旗、終局時の死に石の確認 (残り時間付き)、レーティングの変動を表示する。
  通信が不安定なときは自動でつなぎ直し、届かなかった手を知らせる。
  OGS の規約で対局中の碁ソフトの助けが禁止されているので、対局中は解析・読み筋・終局判定・AI との対局など対局に使わない項目を押せなくする (終局後は使える)
- 碁盤は実物と同じく少し縦長。座標は盤の外の欄に、上辺が数字・左辺がアルファベット (左上が 1A)
- 折りたたみスマホを広げたとき・タブレットを横長にしたとき (幅 840dp 以上) は、盤をなるべく大きくするため、
  左からメニューボタン・盤・(上の対局者・読み筋カード・下の対局者) の3列にする

## ビルド
Android Studio で開いてビルドするだけです。

- KataGo のネットワークはリポジトリに含めず、ビルド時に `downloadKataGoModel` タスクが
  `app/src/main/assets/` にダウンロードします。
  - 9路盤 (「強い」): `kata9x9-b18c384nbt-20231025` (約 98MB, [katagotraining.org](https://katagotraining.org/extra_networks/))
  - 9路以外 (「強い」): `kata1-b18c384nbt-s9996604416-d4316597426` (約 98MB, [katagotraining.org](https://katagotraining.org/networks/))
  - すべての盤 (「速い」と「この局面から全て解析」): `g170e-b10c128-s1141046784-d204142634` (約 14MB, [KataGo v1.3](https://github.com/lightvector/KataGo/releases/tag/v1.3))
  - テキスト形式 (.txt.gz) だけで配布されているネットは、端末での読み込みが遅いのでダウンロード後にバイナリ形式に変換する
    (KataGo の `neuralnet/desc.cpp` に変換後の形式を読む `readBlockFloats` を追加している)
- NDK (CMake 3.22.1) で `app/src/main/cpp` の KataGo をビルドします (arm64-v8a, x86_64)。

## 構成
| パス | 内容 |
|---|---|
| `app/src/main/cpp/KataGo/` | KataGo v1.18.2 の `cpp/` のうち GTP に必要な部分 (MIT) |
| `app/src/main/cpp/eigen/` | Eigen 3.4.0 の MPL2 部分のみ (`EIGEN_MPL2_ONLY`) |
| `app/src/main/cpp/native-lib-katago.cpp` | JNI。cin/cout を差し替えて `MainCmds::gtp()` を同一プロセスで動かす |
| `KataGoEngine.kt` / `GtpClient.kt` | エンジンの起動と GTP のやり取り |
| `GoGame.kt` | 盤面と囲碁のルール (取り・コウ・自殺手・パス) |
| `GameViewModel.kt` | 対局の進行、エンジンとの局面同期 |
| `GoNode.kt` | 棋譜の樹形図 (分岐・形勢) |
| `PvNumbering.kt` | 読み筋を新聞の棋譜と同じく番号付きの一枚の図にする |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | OGS との通信 (ログイン・自動マッチング・対局)、対局の状態、ログイン画面と対局条件の画面 |
| `KifuHistory.kt` | 過去の棋譜の保存・ZIP のエクスポート/インポート (ShogiGUI から移植) |
| `KifuSources.kt` / `Bzip2InputStream.kt` | インポートする SGF をファイル・圧縮ファイル・フォルダから取り出す、bzip2 の展開 |
| `Sgf.kt` / `SgfParser.kt` / `KifuTime.kt` | SGF の書き出し・読み込み、棋譜の持ち時間 |
| `SgfDownloader.kt` | 共有された URL から棋譜を取ってくる |
| `GoBoardView.kt` | 碁盤の描画 |
| `GoUIComponents.kt` | 読み筋カード・対局者表示・樹形図と形勢グラフ (ShogiGUI から移植) |

## ライセンス
GoAI 自体は [MIT License](LICENSE) です。同梱しているサードパーティのソフトウェアとデータのライセンスは
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (アプリ内「情報」画面にも表示) を参照してください。

| コンポーネント | ライセンス |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (MIT 相当) |
| KataGo network kata1-b18c384nbt (9路以外) | KataGo Neural Network License (MIT 相当) |
| KataGo network g170e-b10c128 | CC0 |
| Eigen 3.4.0 | MPL 2.0 |
| TCLAP, ghc::filesystem, half, nlohmann/json | MIT |
| sha2.cpp (Aaron D. Gifford) | BSD-3-Clause |
| AndroidX / Jetpack Compose, Material Symbols | Apache 2.0 |
| OkHttp / Okio | Apache 2.0 |

OGS の Web クライアント ([online-go/online-go.com](https://github.com/online-go/online-go.com)) は AGPL-3.0 ですが、
そのコードは使っていません。OGS との通信は、OGS の [goban](https://github.com/online-go/goban) ライブラリ (Apache-2.0)
にある通信の型定義を見て、このアプリで書いたものです。このアプリは OGS とは関係ありません。

## Privacy
[privacyPolicy.txt](privacyPolicy.txt)
