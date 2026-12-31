# GoAI (바둑 기보 분석+OGS)

[日本語](README.md) | [English](README.en.md) | 한국어 | [简体中文](README.zh.md) | [繁體中文](README.zh-Hant.md)

Android용 무료 오픈 소스 바둑 앱 (Kotlin / Jetpack Compose). 5줄부터 21줄까지 (5·7·9·13·19·21줄) 바둑판을 지원합니다.
AI는 [KataGo](https://github.com/lightvector/KataGo)를 사용하며, 기기 안 (CPU, Eigen 백엔드)에서만 동작합니다.
[online-go.com](https://online-go.com) (OGS)에서 사람과 대국할 수도 있습니다 (OGS 공식 앱은 아닙니다).
화면은 일본어·영어·한국어·중국어 (간체·번체)를 지원합니다.

## 기능
화면 구성 (하단 버튼, 왼쪽 위 메뉴, 수읽기 카드, 형세 그래프가 붙은 트리, 지난 기보)은
[ShogiGUI](https://github.com/tamaikeiichi/ShogiGUI)에 맞추었습니다.

- 검토: 흑백 어느 돌이든 자유롭게 놓을 수 있습니다. 메뉴의 "흑을 잡고 대국" / "백을 잡고 대국"으로 현재 국면부터 KataGo와 대국합니다
- 분석: 후보수를 바둑판 위와 수읽기 카드에 표시합니다. 카드에는 첫 수와 수읽기 끝의 형세 (승률·집 수)를 보여 주고,
  탭하면 분석을 멈추고 수읽기를 색이 있는 변화도로 바둑판 위에 번호를 붙여 펼칩니다.
  분석을 멈추면 바둑판 위의 후보수가 2초에 걸쳐 반투명해집니다. 돌을 따낸 뒤 같은 점에 둔 수는 신문 기보처럼 바둑판 밖에 적습니다
- 이 국면부터 모두 분석: 본보의 마지막까지 한 수씩 정해진 시간 (설정의 슬라이더)만큼 분석해 형세 그래프를 만듭니다
- 형세 그래프가 붙은 트리 (변화). 승률 막대 그래프 (가운데에서 위아래 끝으로 갈수록 진해짐)에 집 수 꺾은선 (빨강, 20집에서 상한)을 겹칩니다. "본보" 버튼으로 본보로 돌아갑니다
- 메뉴: 새 대국판, 한 수 삭제, 삭제 되돌리기 (몇 단계든), 분기 삭제, 계가, 패스 등. 바둑판을 최대화할 수도 있습니다
- 대국자 이름을 탭하면 이름을 편집할 수 있습니다. 기보에 제한 시간이 있으면 사용 시간과 남은 시간을 표시합니다
- 이미지에서 국면 불러오기: 바둑판 사진·스크린샷·카메라에서 돌의 배치를 읽습니다 (기기 안에서 처리). 다른 앱에서 이미지를 공유해도 됩니다. 차례와 덤을 고르고, 돌 수로 추정한 사석 차이를 고칠 수 있습니다
- 지난 기보: 착수할 때마다 자동 저장. 검색·삭제 (24시간 동안 휴지통에서 되돌릴 수 있음).
  SGF를 ZIP으로 묶어 내보내기. 가져오기는 SGF·압축 파일 (ZIP·tar.gz·tar.bz2)·폴더 (하위 폴더 포함)에서 할 수 있습니다.
  클립보드의 SGF 불러오기, SGF 공유·복사. 다른 앱에서 공유한 SGF나 기보 페이지의 URL도 열 수 있습니다
- 설정: 바둑판 크기 (5~21줄), 돌 놓는 방법 (한 번 탭 / 두 번 탭 (첫 탭은 반투명 돌 표시) / 손가락 위에 반투명 돌을 띄우고 드래그 / 탭한 뒤 확정),
  접바둑 (0~9점), 덤, 네트워크 (강함 / 빠름), 자동 분석 시 생각 시간 (AI는 항상 최선의 수를 두며, 강함은 생각 시간에 따라 달라집니다. "이 국면부터 모두 분석"의 한 수당 시간도 겸합니다)
- 규칙: 일본 규칙 / 중국 규칙 / AGA 규칙. 바둑판 왼쪽 아래의 규칙을 탭해 고릅니다
- 종국 시 KataGo가 사활을 판정해 죽은 돌과 집을 표시합니다
- OGS에서 대국: 메뉴의 "OGS에서 대국"으로 OGS의 자동 매칭을 통해 사람과 대국합니다.
  로그인하지 않았다면 OGS 로그인 화면 (WebView. 비밀번호는 앱을 거치지 않음)을 엽니다.
  매칭 대기 팝업과 메뉴의 "OGS 대국 조건"에서 바둑판 크기·속도·시간 방식·규칙 ("상관없음"도 가능)·접바둑·상대 기력 범위를 바꿀 수 있습니다.
  대국자의 국기, 종국 시 죽은 돌 확인 (남은 시간 포함), 레이팅 변동을 표시합니다.
  통신이 불안정할 때는 자동으로 다시 연결하고, 전달되지 않은 수를 알려 줍니다.
  OGS 규약에서 대국 중 바둑 소프트웨어의 도움을 금지하므로, 대국 중에는 분석·수읽기·계가·AI와의 대국 등 대국에 쓰지 않는 항목을 누를 수 없습니다 (종국 후에는 사용 가능)
- 바둑판은 실물처럼 약간 세로로 깁니다. 좌표는 바둑판 밖의 칸에 표시하며, 위쪽이 숫자·왼쪽이 알파벳입니다 (왼쪽 위가 1A)
- 폴더블 폰을 펼쳤을 때·태블릿을 가로로 놓았을 때 (폭 840dp 이상)는 바둑판을 최대한 크게 하기 위해
  왼쪽부터 메뉴 버튼·바둑판·(위 대국자·수읽기 카드·아래 대국자)의 3열로 배치합니다

## 빌드
Android Studio에서 열어 빌드하기만 하면 됩니다.

- KataGo 네트워크는 저장소에 포함하지 않으며, 빌드할 때 `downloadKataGoModel` 태스크가
  `app/src/main/assets/`에 다운로드합니다.
  - 9줄 ("강함"): `kata9x9-b18c384nbt-20231025` (약 98MB, [katagotraining.org](https://katagotraining.org/extra_networks/))
  - 9줄 이외 ("강함"): `kata1-b18c384nbt-s9996604416-d4316597426` (약 98MB, [katagotraining.org](https://katagotraining.org/networks/))
  - 모든 바둑판 ("빠름"과 "이 국면부터 모두 분석"): `g170e-b10c128-s1141046784-d204142634` (약 14MB, [KataGo v1.3](https://github.com/lightvector/KataGo/releases/tag/v1.3))
  - 텍스트 형식 (.txt.gz)으로만 배포되는 네트워크는 기기에서 불러오기가 느리므로 다운로드 후 바이너리 형식으로 변환합니다
    (KataGo의 `neuralnet/desc.cpp`에 변환된 형식을 읽는 `readBlockFloats`를 추가함)
- NDK (CMake 3.22.1)로 `app/src/main/cpp`의 KataGo를 빌드합니다 (arm64-v8a, x86_64).

## 구성
| 경로 | 내용 |
|---|---|
| `app/src/main/cpp/KataGo/` | KataGo v1.18.2 `cpp/` 중 GTP에 필요한 부분 (MIT) |
| `app/src/main/cpp/eigen/` | Eigen 3.4.0의 MPL2 부분만 (`EIGEN_MPL2_ONLY`) |
| `app/src/main/cpp/native-lib-katago.cpp` | JNI. cin/cout을 바꿔 끼워 `MainCmds::gtp()`를 같은 프로세스에서 실행 |
| `KataGoEngine.kt` / `GtpClient.kt` | 엔진 시작과 GTP 통신 |
| `GoGame.kt` | 바둑판 상태와 바둑 규칙 (따내기·패·자충수·패스) |
| `GameViewModel.kt` | 대국 진행, 엔진과의 국면 동기화 |
| `GoNode.kt` | 기보 트리 (변화·형세) |
| `PvNumbering.kt` | 수읽기를 신문 기보처럼 번호가 붙은 한 장의 그림으로 만듦 |
| `OgsClient.kt` / `OgsGame.kt` / `OgsUI.kt` | OGS 통신 (로그인·자동 매칭·대국), 대국 상태, 로그인 화면과 대국 조건 화면 |
| `KifuHistory.kt` | 지난 기보 저장·ZIP 내보내기/가져오기 (ShogiGUI에서 이식) |
| `KifuSources.kt` / `Bzip2InputStream.kt` | 가져올 SGF를 파일·압축 파일·폴더에서 꺼냄, bzip2 압축 해제 |
| `Sgf.kt` / `SgfParser.kt` / `KifuTime.kt` | SGF 쓰기·읽기, 기보의 제한 시간 |
| `SgfDownloader.kt` | 공유된 URL에서 기보를 가져옴 |
| `GoBoardView.kt` | 바둑판 그리기 |
| `GoUIComponents.kt` | 수읽기 카드·대국자 표시·트리와 형세 그래프 (ShogiGUI에서 이식) |

## 라이선스
GoAI 자체는 [MIT License](LICENSE)입니다. 함께 포함된 서드파티 소프트웨어와 데이터의 라이선스는
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) (앱 안 "정보" 화면에도 표시)를 참고하세요.

| 구성 요소 | 라이선스 |
|---|---|
| KataGo v1.18.2 | MIT |
| KataGo 9x9 network (kata9x9-b18c384nbt-20231025) | KataGo Neural Network License (MIT와 동등) |
| KataGo network kata1-b18c384nbt (9줄 이외) | KataGo Neural Network License (MIT와 동등) |
| KataGo network g170e-b10c128 | CC0 |
| Eigen 3.4.0 | MPL 2.0 |
| TCLAP, ghc::filesystem, half, nlohmann/json | MIT |
| sha2.cpp (Aaron D. Gifford) | BSD-3-Clause |
| AndroidX / Jetpack Compose, Material Symbols | Apache 2.0 |
| OkHttp / Okio | Apache 2.0 |

OGS의 웹 클라이언트 ([online-go/online-go.com](https://github.com/online-go/online-go.com))는 AGPL-3.0이지만,
그 코드는 사용하지 않았습니다. OGS와의 통신은 OGS의 [goban](https://github.com/online-go/goban) 라이브러리 (Apache-2.0)에
있는 통신 타입 정의를 참고해 이 앱에서 작성한 것입니다. 이 앱은 OGS와 관계가 없습니다.

## Privacy
[privacyPolicy.txt](privacyPolicy.txt)
