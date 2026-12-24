package com.lcr.twittersaver

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * 다운로드 완료 시 (앱 전용 임시 폴더에 받은 파일):
 *  1. 영상이면 mp4 헤더(mvhd/tkhd/mdhd)의 생성·수정 시각을 지금으로 덮어씀
 *  2. 갤러리(MediaStore)에 새로 등록 → 촬영일 = 다운로드한 시점
 *  3. 임시 파일 삭제
 */
class DownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
        if (id < 0) return
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try { publish(app, id); Progress.done(id) }
            catch (e: Exception) { Log.w(TAG, "publish failed", e); Progress.failed(id, "저장 실패: ${e.message}") }
            finally { pending.finish() }
        }.start()
    }

    private fun publish(ctx: Context, id: Long) {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        var local: File? = null
        var mime = ""
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) throw IOException("다운로드 기록이 없어요")
            if (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) != DownloadManager.STATUS_SUCCESSFUL) {
                val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                dm.remove(id); throw IOException("다운로드 오류 ($reason)")
            }
            mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)).orEmpty()
            c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.let { local = File(Uri.parse(it).path!!) }
        }
        val file = local?.takeIf { it.exists() } ?: throw IOException("받은 파일이 없어요")
        val now = System.currentTimeMillis()
        val isVideo = mime.startsWith("video") || file.extension == "mp4"

        if (isVideo) {
            RandomAccessFile(file, "rw").use { raf ->
                val n = Mp4Time.patch(raf.channel, raf.channel, now / 1000)
                Log.i(TAG, "mp4 time patched in $n boxes")
            }
        }

        val uri = if (Build.VERSION.SDK_INT >= 29) insertQ(ctx, file, mime, isVideo, now) else copyLegacy(ctx, file, mime, isVideo)
        Log.i(TAG, "published ${file.name} -> $uri")

        // 임시 파일 + 다운로드 기록 정리 (remove 가 파일도 지움)
        dm.remove(id)
        file.delete()
    }

    private fun insertQ(ctx: Context, file: File, mime: String, isVideo: Boolean, now: Long): Uri? {
        val cr = ctx.contentResolver
        val collection = if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                         else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val dir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime.ifEmpty { if (isVideo) "video/mp4" else "image/jpeg" })
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/${Downloader.FOLDER}")
            put(MediaStore.MediaColumns.DATE_TAKEN, now)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(collection, cv) ?: return null
        try {
            cr.openOutputStream(uri, "w")!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 16) } }
            cr.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
                put(MediaStore.MediaColumns.DATE_TAKEN, now)
            }, null, null)
        } catch (e: Exception) {
            cr.delete(uri, null, null); throw e
        }
        return uri
    }

    @Suppress("DEPRECATION")
    private fun copyLegacy(ctx: Context, file: File, mime: String, isVideo: Boolean): String {
        val dir = File(Environment.getExternalStoragePublicDirectory(
            if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), Downloader.FOLDER)
        dir.mkdirs()
        var dst = File(dir, file.name)
        var i = 1
        while (dst.exists()) dst = File(dir, "${file.nameWithoutExtension}($i).${file.extension}").also { i++ }
        file.copyTo(dst)
        MediaScannerConnection.scanFile(ctx, arrayOf(dst.path), arrayOf(mime), null)
        return dst.path
    }

    companion object { private const val TAG = "TwitterSaver" }
}
