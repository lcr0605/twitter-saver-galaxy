# 트윗 저장 (TwitterSaver)

갤럭시(안드로이드)에서 X(트위터) 게시물의 영상·사진을 **최고화질**로 저장하는 공유 단축 앱.

## Download
**[⬇ Download TwitterSaver.apk (latest)](https://github.com/lcr0605/twitter-saver/releases/latest/download/TwitterSaver.apk)** · [All releases](https://github.com/lcr0605/twitter-saver/releases)

Open the downloaded file on your phone and allow "Install unknown apps" if prompted. (Android 8.0+)

## 사용법
1. X 앱에서 게시물 → **공유** → 목록에서 **트윗 저장** 선택
2. 영상/GIF만 있는 게시물 → 바로 다운로드 시작 (가장 높은 비트레이트 mp4)
3. 사진이 있는 게시물 → 하단 시트에 목록 표시 → 탭해서 선택/해제 → **다운로드**
4. 앱 아이콘을 눌러 링크를 붙여넣어도 됨 (클립보드 링크 자동 입력)

다운로드 창을 열어 두면 저장 후 갤러리 첫 화면을 1.5초 보여주고 원래 앱으로 자동 복귀 (창을 닫으면 저장만)

저장 위치: 사진 `Pictures/TwitterSaver/`, 영상 `Movies/TwitterSaver/` (갤러리에 바로 보임)
파일명: `<아이디>_<트윗ID>_<번호>.<확장자>`

## 화질
- **영상**: API가 주는 mp4 variants 중 bitrate 최댓값 (예: 1080p 10.4Mbps)
- **사진**: `name=4096x4096`(X 앱의 "4K로 저장"과 같음)와 `name=orig`를 HEAD로 둘 다 확인하고 더 큰 파일을 받음. 원래 포맷(jpg/png)을 그대로 유지함. PNG로 강제 변환은 픽셀은 같고 용량만 커져서 하지 않음.

## 동작 방식
- `ShareActivity`: `ACTION_SEND text/plain` 공유 대상, 반투명 하단 시트 UI
- `TweetApi`: 링크 → 트윗 ID 추출 → `api.fxtwitter.com` 조회, 실패하면 `api.vxtwitter.com`으로 재시도 (로그인·API키 불필요)
- `Downloader`: 시스템 `DownloadManager`로 앱 전용 임시 폴더에 받음 (알림 없음)
- `DownloadReceiver`: 완료되면 영상 mp4 헤더 시각(`Mp4Time`)을 지금으로 바꾸고 갤러리에 등록 → **갤러리 날짜 = 다운로드한 시점**, 임시 파일 삭제
- `Progress`: 하단 시트에 다운로드 진행률(%) 표시 → 끝나면 자동으로 닫힘, 실패하면 이유 표시 (창을 먼저 닫아도 저장은 계속됨)
- 외부 라이브러리 없음 (Kotlin stdlib만 사용)

## 빌드
```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk  (개인용이라 debug 키로 서명됨)
adb install -r app/build/outputs/apk/release/app-release.apk
```
`local.properties`에 `sdk.dir=/Users/<you>/Library/Android/sdk` 필요.

## 한계
- 비공개(잠금) 계정의 트윗이나 일부 민감 콘텐츠는 못 가져올 수 있음
- fxtwitter/vxtwitter는 서드파티 서비스라 막히면 `TweetApi.kt`에서 다른 방식으로 바꿔야 함
