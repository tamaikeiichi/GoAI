# GoAI (圍棋棋譜分析+OGS)

[日本語](README.md) | [English](README.en.md) | [한국어](README.ko.md) | [简体中文](README.zh.md) | 繁體中文

免費開源的 Android 圍棋應用程式 (Kotlin / Jetpack Compose),支援 5 路到 21 路 (5、7、9、13、19、21 路) 棋盤。
AI 使用 [KataGo](https://github.com/lightvector/KataGo),完全在裝置上 (CPU,Eigen 後端) 執行。
也可以在 [online-go.com](https://online-go.com) (OGS) 上與真人對局 (本應用程式不是 OGS 官方應用程式)。
介面支援日文、英文、韓文和中文 (簡體、繁體)。

## 功能
畫面配置 (底部按鈕、左上角選單、變化圖卡片、附形勢圖的棋譜樹、歷史棋譜) 與
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI) 保持一致。

- 研究:可以自由放置黑白棋子。透過選單中的「執黑對局」/「執白對局」,從目前局面開始與 KataGo 對局
- 分析:在棋盤上和變化圖卡片中顯示候選著手。卡片顯示第一手以及變化末端的形勢 (勝率、目數),
  點擊卡片會停止分析,並在棋盤上以帶顏色、帶編號的分支展開該變化。
  停止分析後,棋盤上的候選著手會在 2 秒內漸變為半透明。棋子被提後在同一點落下的著手,會像報紙棋譜一樣寫在棋盤外
- 從此局面全部分析:直到主線的最後一手,每手依固定時間 (設定中的滑桿) 分析,並產生形勢圖
- 附形勢圖的棋譜樹 (分支)。在勝率長條圖 (從中央向上下兩端逐漸加深) 上疊加目數折線 (紅色,20 目封頂)。點擊「主線」按鈕返回主線
- 選單:新棋盤、刪除一手、復原刪除 (可多步)、刪除分支、形勢判斷、虛手等。也可以將棋盤最大化
- 點擊對局者名字即可編輯。如果棋譜帶有用時資訊,會顯示已用時間和剩餘時間
- 從圖片讀取局面:辨識照片、截圖或相機畫面中的棋子 (在裝置上處理)。也可以從其他應用程式分享圖片。選擇輪到誰下和貼目,提子差根據棋子數推算,可以調整
- 歷史棋譜:每次落子自動儲存。搜尋、刪除 (24 小時內可從垃圾桶復原)。
  將 SGF 打包為 ZIP 匯出。可從 SGF、壓縮檔 (ZIP、tar.gz、tar.bz2) 和資料夾 (包括子資料夾) 匯入。
  載入剪貼簿中的 SGF,分享、複製 SGF。也可以開啟其他應用程式分享的 SGF 以及棋譜頁面的 URL
- 設定:棋盤大小 (5~21 路)、落子方式 (單擊 / 雙擊 (第一次點擊顯示半透明棋子) / 在手指上方顯示半透明棋子並拖曳 / 點擊後確定)、
  讓子 (0~9 子)、貼目、網路 (強 / 快)、自動分析的思考時間 (AI 總是下最佳著手,強度取決於思考時間。同時也是「從此局面全部分析」中每手的時間)
- 規則:日本規則 / 中國規則 / AGA 規則。點擊棋盤左下角的規則進行選擇
- 終局時由 KataGo 判斷死活,顯示死子和地
- 在 OGS 對局:透過選單中的「在 OGS 對局」,在 OGS 上自動配對,與真人對局。
  如果尚未登入,會開啟 OGS 的登入頁面 (WebView,密碼不經過本應用程式)。
  在等待配對的彈出視窗和選單中的「OGS 對局條件」裡,可以變更棋盤大小、速度、計時方式、規則 (可選「不限」)、讓子以及對手棋力範圍。
  顯示對局者的國旗、終局時的死子確認 (附剩餘時間) 以及積分變化。
  網路不穩定時會自動重新連線,並提示未送達的著手。
  由於 OGS 規約禁止在對局中借助圍棋軟體,對局中分析、變化圖、形勢判斷、與 AI 對局等對局用不到的項目將無法使用 (終局後可以使用)
- 棋盤與實物一樣略呈直長。座標顯示在棋盤外的邊欄中,上邊為數字、左邊為字母 (左上角為 1A)
- 展開摺疊手機或橫放平板 (寬度 840dp 以上) 時,為使棋盤盡可能大,
  從左到右分為選單按鈕、棋盤、(上方對局者、變化圖卡片、下方對局者) 三欄

## 建置
用 Android Studio 開啟並建置即可。

- KataGo 網路不包含在儲存庫中,建置時由 `downloadKataGoModel` 工作下載到
  `app/src/main/assets/`。
  - 9 路 (「強」):`kata9x9-b18c384nbt-20231025` (約 98MB,[katagotraining.org](https://katagotraining.org/extra_networks/))
  - 9 路以外 (「強」):`kata1-b18c384nbt-s9996604416-d4316597426` (約 98MB,[katagotraining.org](https://katagotraining.org/networks/))
  - 所有棋盤 (「快」以及「從此局面全部分析」):`g170e-b10c128-s1141046784-d204142634` (約 14MB,[KataGo v1.3](https://github.com/lightvector/KataGo/releases/tag/v1.3))
  - 僅以文字格式 (.txt.gz) 發布的網路在裝置上載入較慢,因此下載後會轉換為二進位格式
    (在 KataGo 的 `neuralnet/desc.cpp` 中加入了讀取轉換後格式的 `readBlockFloats`)
- 使用 NDK (CMake 3.22.1) 建置 `app/src/main/cpp` 中的 KataGo (arm64-v8a, x86_64)。

## 結構
| 路徑 | 內容 |
|---|---|
| `app/src/main/cpp/KataGo/` | KataGo v1.18.2 `cpp/` 中 GTP 所需的部分 (MIT) |
| `app/src/main/cpp/eigen/` | 僅 Eigen 3.4.0 的 MPL2 部分 (`EIGEN_MPL2_ONLY`) |
| `app/src/main/cpp/native-lib-katago.cpp` | JNI。替換 cin/cout,在同一行程中執行 `MainCmds::gtp()` |
| `KataGoEngine.kt` / `GtpClient.kt` | 引擎啟動與 GTP 通訊 |
| `GoGame.kt` | 棋盤狀態與圍棋規則 (提子、劫、自殺、虛手) |
| `GameViewModel.kt` | 對局進行,與引擎同步局面 |
| `GoNode.kt` | 棋譜樹 (分支、形勢) |
| `PvNumbering.kt` | 像報紙棋譜一樣,把變化畫成一張帶編號的圖 |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | 與 OGS 的通訊 (登入、自動配對、對局)、對局狀態、登入畫面與對局條件畫面 |
| `KifuHistory.kt` | 歷史棋譜的儲存、ZIP 匯出/匯入 (從 ShogiGUI 移植) |
| `KifuSources.kt` / `Bzip2InputStream.kt` | 從檔案、壓縮檔、資料夾中取出要匯入的 SGF,bzip2 解壓縮 |
| `Sgf.kt` / `SgfParser.kt` / `KifuTime.kt` | SGF 的寫出與讀取,棋譜的用時資訊 |
| `SgfDownloader.kt` | 從分享的 URL 取得棋譜 |
| `GoBoardView.kt` | 棋盤繪製 |
| `GoUIComponents.kt` | 變化圖卡片、對局者顯示、棋譜樹與形勢圖 (從 ShogiGUI 移植) |

## 授權
GoAI 本身採用 [MIT License](LICENSE)。所附帶的第三方軟體和資料的授權請參閱
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (也顯示在應用程式內的「關於」頁面)。

| 元件 | 授權 |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (相當於 MIT) |
| KataGo network kata1-b18c384nbt (9 路以外) | KataGo Neural Network License (相當於 MIT) |
| KataGo network g170e-b10c128 | CC0 |
| Eigen 3.4.0 | MPL 2.0 |
| TCLAP, ghc::filesystem, half, nlohmann/json | MIT |
| sha2.cpp (Aaron D. Gifford) | BSD-3-Clause |
| AndroidX / Jetpack Compose, Material Symbols | Apache 2.0 |
| OkHttp / Okio | Apache 2.0 |

OGS 的網頁用戶端 ([online-go/online-go.com](https://github.com/online-go/online-go.com)) 採用 AGPL-3.0,
但本應用程式沒有使用其程式碼。與 OGS 的通訊是參考 OGS 的 [goban](https://github.com/online-go/goban) 函式庫 (Apache-2.0)
中的通訊型別定義,由本應用程式自行撰寫的。本應用程式與 OGS 無關。

## Privacy
[privacyPolicy.txt](privacyPolicy.txt)
