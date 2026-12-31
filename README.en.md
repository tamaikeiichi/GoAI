# GoAI (Go Game Analysis+OGS)

[日本語](README.md) | English | [한국어](README.ko.md) | [简体中文](README.zh.md) | [繁體中文](README.zh-Hant.md)

A free, open source Go (baduk / weiqi) app for Android (Kotlin / Jetpack Compose), supporting boards from 5x5 to 21x21 (5, 7, 9, 13, 19 and 21).
The AI is [KataGo](https://github.com/lightvector/KataGo), running fully on-device (CPU, Eigen backend).
You can also play people on [online-go.com](https://online-go.com) (OGS); this is not an official OGS app.
The UI is available in Japanese, English, Korean and Chinese (Simplified and Traditional).

## Features
The screen layout (buttons at the bottom, menu at the top left, principal variation cards, game tree with an evaluation graph, and past games) follows
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI).

- Study: place black and white stones freely. Use "Play as Black" / "Play as White" in the menu to play against KataGo from the current position
- Analysis: candidate moves are shown on the board and in principal variation cards. Each card shows the first move and the evaluation (win rate and score) at the end of the line.
  Tapping a card stops the analysis and lays out the line on the board as a colored, numbered variation.
  When analysis stops, the candidate moves on the board fade to translucent over 2 seconds. A move played on a point where stones were captured earlier is written outside the board, as in newspaper game records
- Analyze all from here: analyzes each move to the end of the main line for a fixed time (set with a slider in Settings) and builds the evaluation graph
- Game tree (variations) with an evaluation graph: a win rate bar chart (darker toward the top and bottom edges from the center) overlaid with a score line (red, clipped at 20 points). The "Main line" button returns to the main line
- Menu: New board, Delete last move, Undo delete (any number of steps), Delete branches, Score the position, Pass and more. You can also maximize the board
- Tap a player's name to edit it. If the game record has time settings, time used and time left are shown
- Read a position from an image: recognizes the stones in a photo, a screenshot or the camera view (processed on the device). You can also share an image from another app. Choose whose turn it is and the komi; the difference in prisoners is estimated from the stone counts and can be adjusted
- Past games: games are saved automatically after every move. Search and delete (deleted games can be restored from the trash for 24 hours).
  Export SGF files as a ZIP. Import from SGF files, archives (ZIP, tar.gz, tar.bz2) and folders (including subfolders).
  Load SGF from the clipboard, share or copy SGF. SGF files shared from other apps, and URLs of game record pages, can also be opened
- Settings: board size (5x5 to 21x21), stone placement (single tap / double tap (the first tap shows a translucent stone) / drag with a translucent stone shown above your finger / tap, then Confirm),
  handicap (0–9 stones), komi, network (Strong / Fast), and think time for auto analysis (the AI always plays its best move; its strength depends on thinking time. This is also the per-move time for "Analyze all from here")
- Rules: Japanese / Chinese / AGA. Tap the rules at the bottom left of the board to choose
- At the end of a game, KataGo judges life and death and shows dead stones and territory
- Play on OGS: "Play on OGS" in the menu finds a human opponent via OGS automatch.
  If you are not logged in, the OGS login page opens (in a WebView; your password never passes through the app).
  From the matchmaking popup and "OGS game settings" in the menu you can change the board size, speed, time control, rules ("Any" is allowed), handicap and the opponent's rank range.
  Players' flags, dead stone review at the end of the game (with time left) and rating changes are shown.
  When the connection is unstable, the app reconnects automatically and tells you if a move did not reach OGS.
  Because OGS's terms prohibit help from Go software during games, analysis, principal variations, scoring, playing against the AI and other items not used for the game are disabled during an OGS game (they are available after it ends)
- The board is slightly taller than wide, like a real board. Coordinates are shown in margins outside the board: numbers along the top, letters along the left (top left is 1A)
- On an unfolded foldable phone or a tablet in landscape (width 840dp or more), the layout switches to three columns to make the board as large as possible:
  menu buttons, board, and (top player, principal variation cards, bottom player)

## Build
Just open the project in Android Studio and build.

- KataGo networks are not included in the repository; the `downloadKataGoModel` task downloads them into
  `app/src/main/assets/` at build time.
  - 9x9 ("Strong"): `kata9x9-b18c384nbt-20231025` (about 98MB, [katagotraining.org](https://katagotraining.org/extra_networks/))
  - Other boards ("Strong"): `kata1-b18c384nbt-s9996604416-d4316597426` (about 98MB, [katagotraining.org](https://katagotraining.org/networks/))
  - All boards ("Fast" and "Analyze all from here"): `g170e-b10c128-s1141046784-d204142634` (about 14MB, [KataGo v1.3](https://github.com/lightvector/KataGo/releases/tag/v1.3))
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
| `PvNumbering.kt` | Draws a principal variation as one numbered diagram, like newspaper game records |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | OGS communication (login, automatch, games), game state, login screen and game settings screen |
| `KifuHistory.kt` | Saving past games and ZIP export/import (ported from ShogiGUI) |
| `KifuSources.kt` / `Bzip2InputStream.kt` | Extracting SGF files to import from files, archives and folders; bzip2 decompression |
| `Sgf.kt` / `SgfParser.kt` / `KifuTime.kt` | SGF writing and parsing, time settings in game records |
| `SgfDownloader.kt` | Fetching game records from shared URLs |
| `GoBoardView.kt` | Board rendering |
| `GoUIComponents.kt` | Principal variation cards, player display, game tree and evaluation graph (ported from ShogiGUI) |

## License
GoAI itself is under the [MIT License](LICENSE). For the licenses of bundled third-party software and data, see
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (also shown on the in-app "About" screen).

| Component | License |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (MIT-like) |
| KataGo network kata1-b18c384nbt (boards other than 9x9) | KataGo Neural Network License (MIT-like) |
| KataGo network g170e-b10c128 | CC0 |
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
