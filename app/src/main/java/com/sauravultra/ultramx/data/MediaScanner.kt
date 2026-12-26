package com.sauravultra.ultramx.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object MediaScanner {

    private val thumbCache = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 10L).toInt().coerceIn(8192, 49152)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val thumbDispatcher = Dispatchers.IO.limitedParallelism(4)

    suspend fun scanLibrary(context: Context, sortOrder: SortOrder): Pair<List<VideoFolder>, List<VideoItem>> =
        withContext(Dispatchers.IO) {
            val videos = mutableListOf<VideoItem>()
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.BUCKET_ID,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.MIME_TYPE
            )

            val queryUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                "${MediaStore.Video.Media.IS_TRASHED} = 0 AND ${MediaStore.Video.Media.IS_PENDING} = 0"
            } else null
            context.contentResolver.query(
                queryUri,
                projection,
                selection,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(queryUri, id)
                    val displayName = cursor.getString(nameCol) ?: "Video"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    if (displayName.startsWith(".trashed-", ignoreCase = true) ||
                        title.startsWith(".trashed-", ignoreCase = true) ||
                        path.contains("/.trashed-", ignoreCase = true) ||
                        path.contains("/.Trash/", ignoreCase = true)
                    ) {
                        continue
                    }
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "root" else "root"
                    val folderName = if (bucketNameCol >= 0) {
                        cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Internal Storage"
                    } else {
                        "Internal Storage"
                    }
                    var durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    var sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (sizeBytes <= 0L && path.isNotBlank()) {
                        sizeBytes = runCatching { File(path).length() }.getOrDefault(0L)
                    }
                    var width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    var height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    if (durationMs <= 0L && path.isNotBlank() && File(path).canRead()) {
                        val (pDur, pW, pH) = probeVideoMeta(path)
                        if (pDur > 0L) durationMs = pDur
                        if (width <= 0 && pW > 0) width = pW
                        if (height <= 0 && pH > 0) height = pH
                    }
                    val dateAdded = cursor.getLong(dateCol)
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*"

                    if (sizeBytes > 0L) {
                        videos.add(
                            VideoItem(
                                id = id,
                                title = title,
                                displayName = displayName,
                                uriString = contentUri.toString(),
                                path = path,
                                folderName = folderName,
                                bucketId = bucketId,
                                durationMs = durationMs,
                                sizeBytes = sizeBytes,
                                width = width,
                                height = height,
                                dateAddedSec = dateAdded,
                                mimeType = mime
                            )
                        )
                    }
                }
            }

            // Fallback: pick up very long / large videos (e.g. 8-10h MKV/TS/MP4) indexed under Files
            val seenPaths = videos.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }.toHashSet()
            val videoExts = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "flv", "ts", "3gp", "wmv", "mpg", "mpeg")
            val filesUri = MediaStore.Files.getContentUri("external")
            val filesProj = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_ADDED,
                MediaStore.Files.FileColumns.MIME_TYPE
            )
            runCatching {
                context.contentResolver.query(
                    filesUri,
                    filesProj,
                    "${MediaStore.Files.FileColumns.MEDIA_TYPE} != ?",
                    arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_NONE.toString()),
                    "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                )?.use { fc ->
                    val fIdCol = fc.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val fNameCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val fDataCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    val fSizeCol = fc.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    val fDateCol = fc.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                    val fMimeCol = fc.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                    while (fc.moveToNext()) {
                        val path = if (fDataCol >= 0) fc.getString(fDataCol) ?: "" else ""
                        if (path.isBlank() || path in seenPaths) continue
                        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (ext !in videoExts) continue
                        val file = File(path)
                        if (!file.exists() || !file.isFile) continue
                        val sizeBytes = (if (fSizeCol >= 0) fc.getLong(fSizeCol) else 0L)
                            .let { if (it > 0L) it else file.length() }
                        if (sizeBytes <= 0L) continue
                        val id = fc.getLong(fIdCol)
                        val displayName = (if (fNameCol >= 0) fc.getString(fNameCol) else null) ?: file.name
                        val folderName = file.parentFile?.name ?: "Internal Storage"
                        val bucketId = folderName.lowercase(Locale.ROOT)
                        val dateAdded = if (fDateCol >= 0) fc.getLong(fDateCol) else (file.lastModified() / 1000L)
                        val mime = (if (fMimeCol >= 0) fc.getString(fMimeCol) else null) ?: "video/*"
                        seenPaths.add(path)
                        videos.add(
                            VideoItem(
                                id = id,
                                title = displayName.substringBeforeLast('.'),
                                displayName = displayName,
                                uriString = Uri.fromFile(file).toString(),
                                path = path,
                                folderName = folderName,
                                bucketId = bucketId,
                                durationMs = 0L,
                                sizeBytes = sizeBytes,
                                width = 0,
                                height = 0,
                                dateAddedSec = dateAdded,
                                mimeType = mime
                            )
                        )
                    }
                }
            }

            // Direct scan of Downloads & Movies for ongoing downloads and >5h videos not yet indexed
            val scanDirs = listOf(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            )
            scanDirs.forEach { dir ->
                if (dir != null && dir.exists() && dir.canRead()) {
                    runCatching {
                        dir.walkTopDown().maxDepth(3).forEach { file ->
                            if (!file.isFile) return@forEach
                            val path = file.absolutePath
                            if (path in seenPaths) return@forEach
                            val ext = file.extension.lowercase(Locale.ROOT)
                            if (ext !in videoExts) return@forEach
                            val sizeBytes = file.length()
                            if (sizeBytes <= 0L) return@forEach
                            seenPaths.add(path)
                            val folderName = file.parentFile?.name ?: dir.name
                            val (durMs, w, h) = probeVideoMeta(path)
                            videos.add(
                                VideoItem(
                                    id = (path.hashCode().toLong() and 0x7FFFFFFFL).coerceAtLeast(1L),
                                    title = file.nameWithoutExtension,
                                    displayName = file.name,
                                    uriString = Uri.fromFile(file).toString(),
                                    path = path,
                                    folderName = folderName,
                                    bucketId = folderName.lowercase(Locale.ROOT),
                                    durationMs = durMs,
                                    sizeBytes = sizeBytes,
                                    width = w,
                                    height = h,
                                    dateAddedSec = file.lastModified() / 1000L,
                                    mimeType = "video/*"
                                )
                            )
                        }
                    }
                }
            }

            val sortedVideos = sortVideos(videos, sortOrder)
            val folders = sortedVideos
                .groupBy { it.bucketId }
                .map { (bucketId, list) ->
                    val first = list.first()
                    val folderPath = first.path.substringBeforeLast('/', first.folderName)
                    VideoFolder(
                        bucketId = bucketId,
                        name = first.folderName,
                        path = folderPath,
                        videos = sortVideos(list, sortOrder),
                        totalSizeBytes = list.sumOf { it.sizeBytes },
                        latestDateSec = list.maxOfOrNull { it.dateAddedSec } ?: 0L
                    )
                }
            val sortedFolders = when (sortOrder) {
                SortOrder.DATE_DESC -> folders.sortedByDescending { it.latestDateSec }
                SortOrder.DATE_ASC -> folders.sortedBy { it.latestDateSec }
                SortOrder.NAME_ASC -> folders.sortedBy { it.name.lowercase(Locale.ROOT) }
                SortOrder.NAME_DESC -> folders.sortedByDescending { it.name.lowercase(Locale.ROOT) }
                SortOrder.SIZE_DESC -> folders.sortedByDescending { it.totalSizeBytes }
                SortOrder.DURATION_DESC -> folders.sortedByDescending { f -> f.videos.sumOf { it.durationMs } }
            }

            Pair(sortedFolders, sortedVideos)
        }

    private fun probeVideoMeta(path: String): Triple<Long, Int, Int> {
        val mmr = android.media.MediaMetadataRetriever()
        return try {
            mmr.setDataSource(path)
            val dur = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            Triple(dur, w, h)
        } catch (_: Exception) {
            Triple(0L, 0, 0)
        } finally {
            runCatching { mmr.release() }
        }
    }

    fun sortVideos(videos: List<VideoItem>, order: SortOrder): List<VideoItem> {
        return when (order) {
            SortOrder.DATE_DESC -> videos.sortedByDescending { it.dateAddedSec }
            SortOrder.DATE_ASC -> videos.sortedBy { it.dateAddedSec }
            SortOrder.NAME_ASC -> videos.sortedBy { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.NAME_DESC -> videos.sortedByDescending { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
            SortOrder.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
        }
    }

    private fun isNearBlackFrame(bmp: Bitmap): Boolean {
        if (bmp.width < 4 || bmp.height < 4) return false
        val pts = arrayOf(
            bmp.getPixel(bmp.width / 2, bmp.height / 2),
            bmp.getPixel(bmp.width / 4, bmp.height / 4),
            bmp.getPixel(bmp.width * 3 / 4, bmp.height / 4),
            bmp.getPixel(bmp.width / 4, bmp.height * 3 / 4),
            bmp.getPixel(bmp.width * 3 / 4, bmp.height * 3 / 4)
        )
        return pts.all { c ->
            Color.red(c) < 16 && Color.green(c) < 16 && Color.blue(c) < 16
        }
    }

    suspend fun loadThumbnail(context: Context, video: VideoItem): Bitmap? {
        if (video.id <= 0L) return null
        val lastPositionMs = PreferencesManager(context).getSavedPosition(video.uriString)
        val cacheKey = if (lastPositionMs > 0L) "${video.id}_${lastPositionMs / 1000L}" else "${video.id}_0"
        thumbCache.get(cacheKey)?.let { return it }
        return withContext(thumbDispatcher) {
            thumbCache.get(cacheKey)?.let { return@withContext it }

            // 1. Fast persistent disk cache (~2ms) — v3 skips stale empty/black frames
            val diskDir = File(context.cacheDir, "thumbs_v3")
            val diskFile = File(diskDir, "$cacheKey.jpg")
            if (diskFile.exists() && diskFile.length() > 512L) {
                val decoded = runCatching { android.graphics.BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (decoded != null && !isNearBlackFrame(decoded)) {
                    thumbCache.put(cacheKey, decoded)
                    return@withContext decoded
                } else {
                    runCatching { diskFile.delete() }
                }
            }

            val uri = Uri.parse(video.uriString)
            var bmp: Bitmap? = null

            // 2. For unplayed videos, try Android's OS-cached thumbnail FIRST (~5ms),
            //    rejecting pure-black intro frames so they fall through to MediaMetadataRetriever.
            if (lastPositionMs <= 1500L) {
                bmp = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.loadThumbnail(uri, Size(640, 360), null)
                    } else {
                        @Suppress("DEPRECATION")
                        ThumbnailUtils.createVideoThumbnail(video.path, MediaStore.Images.Thumbnails.MINI_KIND)
                    }
                } catch (_: Exception) {
                    null
                }
                if (bmp != null && isNearBlackFrame(bmp)) {
                    bmp = null
                }
            }

            // 3. Robust fallback via MediaMetadataRetriever (URI first, then direct file path)
            if (bmp == null) {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    val sourceSet = try {
                        mmr.setDataSource(context, uri)
                        true
                    } catch (_: Exception) {
                        if (video.path.isNotBlank() && File(video.path).exists()) {
                            runCatching { mmr.setDataSource(video.path); true }.getOrDefault(false)
                        } else {
                            false
                        }
                    }
                    if (sourceSet) {
                        val primaryUs = when {
                            lastPositionMs > 1500L -> lastPositionMs * 1000L
                            video.durationMs > 4000L -> (video.durationMs * 120L).coerceIn(3_000_000L, 25_000_000L)
                            else -> 1_000_000L
                        }
                        val candidates = if (lastPositionMs > 1500L) {
                            listOf(
                                primaryUs to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                primaryUs to android.media.MediaMetadataRetriever.OPTION_CLOSEST,
                                2_000_000L to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                            )
                        } else {
                            val dur = video.durationMs.coerceAtLeast(0L)
                            listOf(
                                primaryUs to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                ((dur * 350L).coerceIn(5_000_000L, 45_000_000L)) to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                ((dur * 550L).coerceIn(8_000_000L, 90_000_000L)) to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                2_000_000L to android.media.MediaMetadataRetriever.OPTION_CLOSEST,
                                0L to android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                            )
                        }
                        for ((tsUs, opt) in candidates) {
                            val cand = try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                    mmr.getScaledFrameAtTime(tsUs, opt, 640, 360)
                                } else {
                                    mmr.getFrameAtTime(tsUs, opt)
                                }
                            } catch (_: Exception) {
                                null
                            }
                            if (cand != null) {
                                bmp = cand
                                if (!isNearBlackFrame(cand)) break
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try {
                        mmr.release()
                    } catch (_: Exception) {
                    }
                }
            }

            if (bmp != null) {
                thumbCache.put(cacheKey, bmp)
                if (!isNearBlackFrame(bmp)) {
                    runCatching {
                        if (!diskDir.exists()) diskDir.mkdirs()
                        java.io.FileOutputStream(diskFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        }
                    }
                }
            }
            bmp
        }
    }

    private val fpsCache = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val fpsDispatcher = Dispatchers.IO.limitedParallelism(2)

    suspend fun loadVideoFps(context: Context, video: VideoItem): Int {
        if (video.id <= 0L) return 0
        fpsCache[video.id]?.let { return it }
        return withContext(fpsDispatcher) {
            fpsCache[video.id]?.let { return@withContext it }
            var fps = 0
            val extractor = android.media.MediaExtractor()
            try {
                if (video.path.isNotBlank() && File(video.path).canRead()) {
                    extractor.setDataSource(video.path)
                } else {
                    extractor.setDataSource(context, Uri.parse(video.uriString), null)
                }
                var videoTrackIdx = -1
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(android.media.MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("video/")) {
                        videoTrackIdx = i
                        if (fmt.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)) {
                            fps = runCatching { fmt.getInteger(android.media.MediaFormat.KEY_FRAME_RATE) }
                                .getOrElse {
                                    runCatching {
                                        kotlin.math.round(fmt.getFloat(android.media.MediaFormat.KEY_FRAME_RATE)).toInt()
                                    }.getOrDefault(0)
                                }
                        }
                        break
                    }
                }
                if (fps <= 0 && videoTrackIdx >= 0) {
                    extractor.selectTrack(videoTrackIdx)
                    val times = ArrayList<Long>(16)
                    var steps = 0
                    while (times.size < 16 && steps < 48) {
                        val t = extractor.sampleTime
                        if (t < 0L) break
                        times.add(t)
                        steps++
                        if (!extractor.advance()) break
                    }
                    val distinct = times.distinct().sorted()
                    if (distinct.size >= 4) {
                        val totalDelta = distinct.last() - distinct.first()
                        val avgDelta = totalDelta.toDouble() / (distinct.size - 1)
                        if (avgDelta > 1000.0) {
                            fps = kotlin.math.round(1_000_000.0 / avgDelta).toInt().coerceIn(1, 240)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    extractor.release()
                } catch (_: Exception) {
                }
            }
            if (fps <= 0) {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    if (video.path.isNotBlank() && File(video.path).canRead()) {
                        mmr.setDataSource(video.path)
                    } else {
                        mmr.setDataSource(context, Uri.parse(video.uriString))
                    }
                    val rateStr = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                    fps = rateStr?.toFloatOrNull()?.let { kotlin.math.round(it).toInt() } ?: 0
                } catch (_: Exception) {
                } finally {
                    runCatching { mmr.release() }
                }
            }
            fpsCache[video.id] = fps
            fps
        }
    }

    fun findSidecarSubtitles(videoPath: String): List<File> {
        if (videoPath.isBlank()) return emptyList()
        val videoFile = File(videoPath)
        val parent = videoFile.parentFile ?: return emptyList()
        if (!parent.exists() || !parent.canRead()) return emptyList()
        val baseName = videoFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val exts = setOf("srt", "vtt", "ass", "ssa", "ttml")
        return parent.listFiles()?.filter { file ->
            file.isFile &&
                file.extension.lowercase(Locale.ROOT) in exts &&
                file.nameWithoutExtension.lowercase(Locale.ROOT).startsWith(baseName)
        } ?: emptyList()
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val seconds = (totalSeconds % 60L).toInt()
        val minutes = ((totalSeconds / 60L) % 60L).toInt()
        val hours = (totalSeconds / 3600L).toInt()
        val sb = StringBuilder(8)
        if (hours > 0) {
            sb.append(hours).append(':')
        }
        if (minutes < 10) sb.append('0')
        sb.append(minutes).append(':')
        if (seconds < 10) sb.append('0')
        sb.append(seconds)
        return sb.toString()
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    data class TransferResult(
        val success: Boolean,
        val pendingDeleteUri: Uri? = null,
        val errorMessage: String? = null
    )

    suspend fun copyOrMoveVideo(
        context: Context,
        video: VideoItem,
        targetFolderPath: String,
        targetFolderName: String,
        isMove: Boolean,
        onProgress: ((Long, Long) -> Unit)? = null
    ): TransferResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val srcUri = Uri.parse(video.uriString)
        val fileName = video.displayName.ifBlank { "${video.title}.mp4" }
        val mime = video.mimeType.ifBlank { "video/mp4" }
        val totalBytes = video.sizeBytes.coerceAtLeast(0L)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relPath = buildRelativePath(targetFolderPath, targetFolderName)
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, mime)
                    put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext TransferResult(false, errorMessage = "Failed to create destination file")

                try {
                    resolver.openInputStream(srcUri)?.use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            copyStreamWithProgress(input, output, totalBytes, onProgress)
                        } ?: return@withContext TransferResult(false, errorMessage = "Could not open destination stream")
                    } ?: return@withContext TransferResult(false, errorMessage = "Could not read source video")

                    val doneValues = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    resolver.update(destUri, doneValues, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(destUri, null, null) }
                    return@withContext TransferResult(false, errorMessage = e.localizedMessage)
                }

                if (isMove) {
                    return@withContext try {
                        val deleted = resolver.delete(srcUri, null, null)
                        if (deleted > 0) {
                            TransferResult(true)
                        } else {
                            TransferResult(true, pendingDeleteUri = srcUri)
                        }
                    } catch (_: SecurityException) {
                        TransferResult(true, pendingDeleteUri = srcUri)
                    }
                }
                TransferResult(true)
            } else {
                val destDir = if (targetFolderPath.isNotBlank()) {
                    File(targetFolderPath)
                } else {
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), targetFolderName)
                }
                if (!destDir.exists()) destDir.mkdirs()
                var destFile = File(destDir, fileName)
                if (destFile.exists()) {
                    val base = destFile.nameWithoutExtension
                    val ext = destFile.extension
                    destFile = File(destDir, "${base}_${System.currentTimeMillis()}.$ext")
                }
                val srcFile = File(video.path)
                if (srcFile.exists()) {
                    val srcLen = srcFile.length().coerceAtLeast(totalBytes)
                    srcFile.inputStream().use { input ->
                        destFile.outputStream().use { output ->
                            copyStreamWithProgress(input, output, srcLen, onProgress)
                        }
                    }
                    if (isMove) {
                        srcFile.delete()
                        runCatching { resolver.delete(srcUri, null, null) }
                    }
                } else {
                    resolver.openInputStream(srcUri)?.use { input ->
                        destFile.outputStream().use { output ->
                            copyStreamWithProgress(input, output, totalBytes, onProgress)
                        }
                    }
                    if (isMove) {
                        runCatching { resolver.delete(srcUri, null, null) }
                    }
                }
                MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mime), null)
                TransferResult(true)
            }
        } catch (e: Exception) {
            TransferResult(false, errorMessage = e.localizedMessage)
        }
    }

    private suspend fun copyStreamWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        totalBytes: Long,
        onProgress: ((Long, Long) -> Unit)?
    ) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        var lastEmitMs = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            copied += read
            val now = android.os.SystemClock.uptimeMillis()
            if (onProgress != null && (now - lastEmitMs >= 80L || (totalBytes > 0L && copied >= totalBytes))) {
                lastEmitMs = now
                withContext(Dispatchers.Main) {
                    onProgress(copied, totalBytes)
                }
            }
        }
        output.flush()
        if (onProgress != null) {
            withContext(Dispatchers.Main) {
                onProgress(copied, totalBytes.coerceAtLeast(copied))
            }
        }
    }

    private fun buildRelativePath(targetFolderPath: String, targetFolderName: String): String {
        val marker = "/storage/emulated/0/"
        val idx = targetFolderPath.indexOf(marker)
        val raw = if (idx >= 0) {
            targetFolderPath.substring(idx + marker.length).trim('/')
        } else {
            "${Environment.DIRECTORY_MOVIES}/$targetFolderName".trim('/')
        }
        val top = raw.substringBefore('/').lowercase(Locale.ROOT)
        val allowedRoots = setOf("movies", "dcim", "pictures", "download", "documents")
        val normalized = if (top in allowedRoots) raw else "${Environment.DIRECTORY_MOVIES}/$targetFolderName"
        return "$normalized/"
    }
}
