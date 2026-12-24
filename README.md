# TwitterSaver

An Android share-sheet app that saves videos and photos from X (Twitter) posts in the **highest quality** available. Built for and tested on a Samsung Galaxy phone.

## Download
**[⬇ Download TwitterSaver.apk (latest)](https://github.com/lcr0605/twitter-saver/releases/latest/download/TwitterSaver.apk)** · [All releases](https://github.com/lcr0605/twitter-saver/releases)

Open the downloaded file on your phone and allow "Install unknown apps" if prompted. (Android 8.0+)

## Usage
The app's interface is in Korean, and it appears on your phone as **트윗 저장**. No login or API key is needed.

1. In X, tap **Share** on a post and choose **트윗 저장** from the list.
2. Posts with only videos or GIFs start downloading right away, using the highest-bitrate mp4.
3. For posts with photos, pick the ones you want in the bottom sheet and tap **다운로드** (Download).
4. You can also open the app and paste a link. A post link on the clipboard is filled in automatically.

The sheet shows download progress. If you keep it open, the gallery appears for 1.5 seconds after saving and you are then returned to the app you came from (Samsung Gallery only). If you close it, the download still finishes in the background.

- **Saved to:** photos in `Pictures/TwitterSaver/`, videos in `Movies/TwitterSaver/`
- **Gallery date:** the time of download
- **Notifications:** none
- **File names:** `<username>_<tweetID>_<number>.<ext>`

## Quality
- **Videos:** the mp4 variant with the highest bitrate returned by the API (for example, 1080p at 10.4 Mbps).
- **Photos:** both `name=4096x4096` (the same as "Save in 4K" in the X app) and `name=orig` are checked with HEAD requests, and the larger file is downloaded. The original format (jpg/png) is kept; converting to PNG would only increase the file size without adding detail.

## How it works
- `MainActivity`: home screen with a link field and instructions
- `ShareActivity`: `ACTION_SEND text/plain` share target with a translucent bottom sheet
- `TweetApi`: extracts the tweet ID from the link and queries `api.fxtwitter.com`, falling back to `api.vxtwitter.com`
- `Downloader`: downloads to an app-only temp folder with the system `DownloadManager` (no notification)
- `Progress`: download progress shown in the sheet, or the reason if a download fails
- `DownloadReceiver`: on completion, sets the mp4 header timestamps to now (`Mp4Time`), adds the file to the gallery, and deletes the temp file
- No external libraries (Kotlin stdlib only)

## Build
```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```
`local.properties` must contain `sdk.dir=/Users/<you>/Library/Android/sdk`. Release builds are signed with the local debug key.

## Limitations
- Posts from private (protected) accounts and some sensitive content may not be available.
- fxtwitter and vxtwitter are third-party services. If they stop working, `TweetApi.kt` needs another source.
