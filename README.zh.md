# GoAI

[日本語](README.md) | [English](README.en.md) | [한국어](README.ko.md) | 中文

免费开源的 Android 围棋应用 (Kotlin / Jetpack Compose),支持 9 路、13 路、19 路棋盘。
AI 使用 [KataGo](https://github.com/lightvector/KataGo),完全在设备上 (CPU,Eigen 后端) 运行。

## 功能
界面布局 (底部按钮、左上角菜单、变化图卡片、带形势图的棋谱树、历史棋谱) 与
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI) 保持一致。

- 研究:可以自由放置黑白棋子。通过菜单中的"执黑对局" / "执白对局",从当前局面开始与 KataGo 对局
- 分析:在棋盘上和变化图卡片中显示候选着法。卡片显示第一手以及变化末端的形势 (胜率、目数),
  点击卡片会停止分析,并在棋盘上以带颜色、带编号的分支展开该变化。
  停止分析后,棋盘上的候选着法会在 2 秒内渐变为半透明。棋子被提后在同一点落下的着法,会像报纸棋谱一样写在棋盘外
- 从此局面全部分析:直到主线的最后一手,每手按固定时间 (设置中的滑块) 分析,并生成形势图
- 带形势图的棋谱树 (分支)。在胜率柱状图 (从中央向上下两端逐渐加深) 上叠加目数折线 (红色,20 目封顶)。点击"主线"按钮返回主线
- 点击对局者名字即可编辑
- 历史棋谱:每次落子自动保存。搜索、删除 (24 小时内可从回收站恢复)。
  将 SGF 打包为 ZIP 导出 / 导入。读取剪贴板中的 SGF,分享、复制 SGF
- 设置:棋盘大小、落子方式 (单击 / 双击 (第一次点击显示半透明棋子) / 在手指上方显示半透明棋子并拖动)、
  日本规则 / 中国规则、让子 (0~9 子)、贴目、自动分析的思考时间 (AI 总是下最佳着法,强度取决于思考时间。同时也是"从此局面全部分析"中每手的时间)
- 终局时由 KataGo 判断死活,显示死子和地
- 在 OGS 对局:通过菜单中的"在 OGS 对局",在 [online-go.com](https://online-go.com) (OGS) 上自动匹配,与真人对局。
  如果尚未登录,会打开 OGS 的登录页面 (WebView,密码不经过本应用)。
  在等待匹配的弹窗和菜单中的"OGS 对局条件"里,可以更改棋盘大小、速度、计时方式、规则、让子以及对手棋力范围。
  由于 OGS 规约禁止在对局中借助围棋软件,对局中无法使用分析、变化图、终局判定以及与 AI 对局 (终局后可以使用)
- 棋盘与实物一样略呈竖长。坐标显示在棋盘外的边栏中,上边为数字、左边为字母 (左上角为 1A)
- 展开折叠屏手机或横置平板 (宽度 840dp 以上) 时,为使棋盘尽可能大,
  从左到右分为菜单按钮、棋盘、(上方对局者、变化图卡片、下方对局者) 三列

## 构建
用 Android Studio 打开并构建即可。

- KataGo 网络不包含在仓库中,构建时由 `downloadKataGoModel` 任务下载到
  `app/src/main/assets/`。
  - 9 路:`kata9x9-b18c384nbt-20231025` (约 98MB,[katagotraining.org](https://katagotraining.org/extra_networks/))
  - 13 路、19 路:`kata1-b18c384nbt-s9996604416-d4316597426` (约 98MB,[katagotraining.org](https://katagotraining.org/networks/))
  - 仅以文本格式 (.txt.gz) 发布的网络在设备上加载较慢,因此下载后会转换为二进制格式
    (在 KataGo 的 `neuralnet/desc.cpp` 中添加了读取转换后格式的 `readBlockFloats`)
- 使用 NDK (CMake 3.22.1) 构建 `app/src/main/cpp` 中的 KataGo (arm64-v8a, x86_64)。

## 结构
| 路径 | 内容 |
|---|---|
| `app/src/main/cpp/KataGo/` | KataGo v1.18.2 `cpp/` 中 GTP 所需的部分 (MIT) |
| `app/src/main/cpp/eigen/` | 仅 Eigen 3.4.0 的 MPL2 部分 (`EIGEN_MPL2_ONLY`) |
| `app/src/main/cpp/native-lib-katago.cpp` | JNI。替换 cin/cout,在同一进程中运行 `MainCmds::gtp()` |
| `KataGoEngine.kt` / `GtpClient.kt` | 引擎启动与 GTP 通信 |
| `GoGame.kt` | 棋盘状态与围棋规则 (提子、劫、自杀、停一手) |
| `GameViewModel.kt` | 对局进行,与引擎同步局面 |
| `GoNode.kt` | 棋谱树 (分支、形势) |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | 与 OGS 的通信 (登录、自动匹配、对局)、对局状态、登录界面与对局条件界面 |
| `KifuHistory.kt` | 历史棋谱的保存、ZIP 导出/导入 (从 ShogiGUI 移植) |
| `Sgf.kt` / `SgfParser.kt` | SGF 的写出与读取 |
| `GoBoardView.kt` | 棋盘绘制 |
| `GoUIComponents.kt` | 变化图卡片、对局者显示、棋谱树与形势图 (从 ShogiGUI 移植) |

## 许可证
GoAI 本身采用 [MIT License](LICENSE)。所附带的第三方软件和数据的许可证请参阅
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (也显示在应用内的"关于"页面)。

| 组件 | 许可证 |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (相当于 MIT) |
| KataGo network kata1-b18c384nbt (13 路、19 路) | KataGo Neural Network License (相当于 MIT) |
| Eigen 3.4.0 | MPL 2.0 |
| TCLAP, ghc::filesystem, half, nlohmann/json | MIT |
| sha2.cpp (Aaron D. Gifford) | BSD-3-Clause |
| AndroidX / Jetpack Compose, Material Symbols | Apache 2.0 |
| OkHttp / Okio | Apache 2.0 |

OGS 的网页客户端 ([online-go/online-go.com](https://github.com/online-go/online-go.com)) 采用 AGPL-3.0,
但本应用没有使用其代码。与 OGS 的通信是参考 OGS 的 [goban](https://github.com/online-go/goban) 库 (Apache-2.0)
中的通信类型定义,由本应用自行编写的。本应用与 OGS 无关。

## Privacy
[privacyPolicy.txt](privacyPolicy.txt)
