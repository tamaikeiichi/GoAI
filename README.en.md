# GoAI

[日本語](README.md) | English | [한국어](README.ko.md) | [中文](README.zh.md)

A free, open source Go (baduk / weiqi) app for Android (Kotlin / Jetpack Compose), supporting 9x9, 13x13 and 19x19 boards.
The AI is [KataGo](https://github.com/lightvector/KataGo), running fully on-device (CPU, Eigen backend).
The UI is available in English and Japanese.

## Features
The screen layout (buttons at the bottom, menu at the top left, principal variation cards, game tree with an evaluation graph, and game history) follows
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI).

- Study: place black and white stones freely. Use "Play as Black" / "Play as White" in the menu to play against KataGo from the current position
- Analysis: candidate moves are shown on the board and in principal variation cards. Each card shows the first move and the evaluation (win rate and score) at the end of the line.
  Tapping a card stops the analysis and lays out the line on the board as a colored, numbered variation.
  When analysis stops, the candidate moves on the board fade to translucent over 2 seconds. A move played on a point where stones were captured earlier is written outside the board, as in newspaper game records
- Analyze all from here: analyzes each move to the end of the main line for a fixed time (set with a slider in Settings) and builds the evaluation graph
- Game tree (variations) with an evaluation graph: a win rate bar chart (darker toward the top and bottom edges from the center) overlaid with a score line (red, clipped at 20 points). The "Main line" button returns to the main line
- Tap a player's name to edit it
- Game history: games are saved automatically after every move. Search and delete (deleted games can be restored from the trash for 24 hours).
  Export / import SGF files as a ZIP. Load SGF from the clipboard, share or copy SGF
- Settings: board size, stone placement (single tap / double tap (the first tap shows a translucent stone) / drag with a translucent stone shown above your finger),
  Japanese / Chinese rules, handicap (0–9 stones), komi, and think time for auto analysis (the AI always plays its best move; its strength depends on thinking time. This is also the per-move time for "Analyze all from here")
- At the end of a game, KataGo judges life and death and shows dead stones and territory
- Play on OGS: "Play on OGS" in the menu finds a human opponent via automatch on [online-go.com](https://online-go.com) (OGS).
  If you are not logged in, the OGS login page opens (in a WebView; your password never passes through the app).
  From the matchmaking popup and "OGS game settings" in the menu you can change the board size, speed, time control, rules, handicap and the opponent's rank range.
  Because OGS's terms prohibit help from Go software during games, analysis, principal variations, scoring and playing against the AI are unavailable during an OGS game (they are available after it ends)
- The board is slightly taller than wide, like a real board. Coordinates are shown in margins outside the board: numbers along the top, letters along the left (top left is 1A)
- On an unfolded foldable phone or a tablet in landscape (width 840dp or more), the layout switches to three columns to make the board as large as possible:
  menu buttons, board, and (top player, principal variation cards, bottom player)

## Build
Just open the project in Android Studio and build.

- KataGo networks are not included in the repository; the `downloadKataGoModel` task downloads them into
  `app/src/main/assets/` at build time.
  - 9x9: `kata9x9-b18c384nbt-20231025` (about 98MB, [katagotraining.org](https://katagotraining.org/extra_networks/))
  - 13x13 / 19x19: `kata1-b18c384nbt-s9996604416-d4316597426` (about 98MB, [katagotraining.org](https://katagotraining.org/networks/))
  - Networks distributed only in text format (.txt.gz) load slowly on the device, so they are converted to a binary format after download
    (`readBlockFloats`, which reads the converted format, is added to KataGo's `neuralnet/desc.cpp`)
- KataGo in `app/src/main/cpp` is built with the NDK (CMake 3.22.1) for arm64-v8a and x86_64.

## Structure
| Path | Contents |
|---|---|
| `app/src/main/cpp/KataGo/` | The parts of KataGo v1.18.2 `cpp/` needed for GTP (MIT) |
| `app/src/main/cpp/eigen/` | Only the MPL2 parts of Eigen 3.4.0 (`EIGEN_MPL2_ONLY`) |
| `app/src/main/cpp/native-lib-katago.cpp` | JNI. Redirects cin/cout to run `MainCmds::gtp()` in the same process |
| `KataGoEngine.kt` / `GtpClient.kt` | Engine startup and GTP communication |
| `GoGame.kt` | Board state and Go rules (captures, ko, suicide, pass) |
| `GameViewModel.kt` | Game flow and position sync with the engine |
| `GoNode.kt` | Game tree (variations and evaluations) |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | OGS communication (login, automatch, games), game state, login screen and game settings screen |
| `KifuHistory.kt` | Saving game history and ZIP export/import (ported from ShogiGUI) |
| `Sgf.kt` / `SgfParser.kt` | SGF writing and parsing |
| `GoBoardView.kt` | Board rendering |
| `GoUIComponents.kt` | Principal variation cards, player display, game tree and evaluation graph (ported from ShogiGUI) |

## License
GoAI itself is under the [MIT License](LICENSE). For the licenses of bundled third-party software and data, see
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (also shown on the in-app "About" screen).

| Component | License |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (MIT-like) |
| KataGo network kata1-b18c384nbt (13x13 / 19x19) | KataGo Neural Network License (MIT-like) |
| Eigen 3.4.0 | MPL 2.0 |
| TCLAP, ghc::filesystem, half, nlohmann/json | MIT |
| sha2.cpp (Aaron D. Gifford) | BSD-3-Clause |
| AndroidX / Jetpack Compose, Material Symbols | Apache 2.0 |
| OkHttp / Okio | Apache 2.0 |

The OGS web client ([online-go/online-go.com](https://github.com/online-go/online-go.com)) is AGPL-3.0,
but none of its code is used. OGS communication was written for this app by referring to the protocol type definitions in OGS's
[goban](https://github.com/online-go/goban) library (Apache-2.0). This app is not affiliated with OGS.

## Privacy
[privacyPolicy.txt](privacyPolicy.txt)
