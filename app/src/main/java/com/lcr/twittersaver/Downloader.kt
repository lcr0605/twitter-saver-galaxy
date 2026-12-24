package com.lcr.twittersaver

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

object Downloader {
    const val FOLDER = "TwitterSaver"

    /** 백그라운드 스레드에서 호출 (사진은 최고화질 확인용 HEAD 요청을 함) */
    fun enqueue(ctx: Context, tweet: Tweet, items: List<Pair<Int, MediaItem>>): List<Progress.Item> {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val started = mutableListOf<Progress.Item>()
        for ((index, item) in items) {
            val n = index + 1
            val (url, dir, ext, mime) = when (item.type) {
                MediaItem.Type.PHOTO -> {
                    val ext = TweetApi.photoExt(item.url)
                    Quad(TweetApi.bestPhotoUrl(item.url), Environment.DIRECTORY_PICTURES, ext,
                        if (ext == "png") "image/png" else "image/jpeg")
                }
                else -> Quad(item.url, Environment.DIRECTORY_MOVIES, "mp4", "video/mp4")
            }
            val name = "${tweet.user}_${tweet.id}_$n.$ext"
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setDescription("트윗 저장")
                .setMimeType(mime)
                .addRequestHeader("User-Agent", "TwitterSaver/1.0 (Android)")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
                // 앱 전용 임시 폴더에 받고, 완료 후 DownloadReceiver 가 갤러리에 등록
                .setDestinationInExternalFilesDir(ctx, dir, name)
            started += Progress.add(dm.enqueue(req))
        }
        return started
    }

    private data class Quad(val a: String, val b: String, val c: String, val d: String)
}
