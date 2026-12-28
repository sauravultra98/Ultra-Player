package com.sauravultra.ultramx.player

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

data class VideoChapter(
    val startMs: Long,
    val title: String
)

/**
 * Pure-Kotlin offline video chapter extractor (zero external dependencies).
 * Supports:
 * - Matroska / WebM (MKV) EBML `Chapters` (via SeekHead lookup or header scan)
 * - MP4 / M4V / MOV `moov/udta/chpl` (Nero / ffmpeg / yt-dlp --embed-chapters)
 * - Sidecar fallback files next to the video (`.info.json`, `.chapters.txt`, `.ffmeta`)
 */
object VideoChapterExtractor {

    private const val EBML_ID = 0x1A45DFA3L
    private const val SEGMENT_ID = 0x18538067L
    private const val SEEK_HEAD_ID = 0x114D9B74L
    private const val SEEK_ID = 0x4DBBL
    private const val SEEK_ELEMENT_ID = 0x53ABL
    private const val SEEK_POSITION_ID = 0x53ACL
    private const val CHAPTERS_ID = 0x1043A770L
    private const val EDITION_ENTRY_ID = 0x45B9L
    private const val CHAPTER_ATOM_ID = 0xB6L
    private const val CHAPTER_TIME_START_ID = 0x91L
    private const val CHAPTER_DISPLAY_ID = 0x80L
    private const val CHAP_STRING_ID = 0x85L
    private const val CLUSTER_ID = 0x1F43B675L

    private const val MAX_CHAPTERS_READ_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private const val MAX_MOOV_SCAN_BYTES = 12 * 1024 * 1024    // 12 MB cap

    fun extract(context: Context, uriString: String, filePath: String = ""): List<VideoChapter> {
        val chapters = try {
            val resolvedFile = resolveLocalFile(uriString, filePath)
            if (resolvedFile != null && resolvedFile.exists() && resolvedFile.canRead()) {
                val embedded = extractFromFile(resolvedFile)
                if (embedded.isNotEmpty()) embedded else extractFromSidecars(resolvedFile)
            } else {
                extractFromContentUri(context, Uri.parse(uriString))
            }
        } catch (_: Throwable) {
            emptyList()
        }
        return normalize(chapters)
    }

    private fun resolveLocalFile(uriString: String, filePath: String): File? {
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            if (f.exists() && f.isFile) return f
        }
        if (uriString.startsWith("file://")) {
            val p = Uri.parse(uriString).path
            if (!p.isNullOrBlank()) {
                val f = File(p)
                if (f.exists() && f.isFile) return f
            }
        }
        return null
    }

    private fun extractFromFile(file: File): List<VideoChapter> {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len < 16L) return emptyList()
            val magic = ByteArray(12)
            raf.readFully(magic)
            raf.seek(0L)
            return when {
                isEbml(magic) -> parseMkvChapters(raf, len)
                isMp4(magic) -> parseMp4Chapters(raf, len)
                else -> emptyList()
            }
        }
    }

    private fun extractFromContentUri(context: Context, uri: Uri): List<VideoChapter> {
        return context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).use { fis ->
                val ch = fis.channel
                val len = ch.size()
                if (len < 16L) return emptyList()
                val buf = java.nio.ByteBuffer.allocate(12)
                if (ch.read(buf) < 12) return emptyList()
                val magic = buf.array()
                ch.position(0L)
                val reader = ChannelReader(ch, len)
                when {
                    isEbml(magic) -> parseMkvChapters(reader)
                    isMp4(magic) -> parseMp4Chapters(reader)
                    else -> emptyList()
                }
            }
        } ?: emptyList()
    }

    private fun isEbml(magic: ByteArray): Boolean =
        magic.size >= 4 &&
            (magic[0].toInt() and 0xFF) == 0x1A &&
            (magic[1].toInt() and 0xFF) == 0x45 &&
            (magic[2].toInt() and 0xFF) == 0xDF &&
            (magic[3].toInt() and 0xFF) == 0xA3

    private fun isMp4(magic: ByteArray): Boolean =
        magic.size >= 8 &&
            magic[4] == 'f'.code.toByte() &&
            magic[5] == 't'.code.toByte() &&
            magic[6] == 'y'.code.toByte() &&
            magic[7] == 'p'.code.toByte()

    private fun normalize(raw: List<VideoChapter>): List<VideoChapter> {
        if (raw.isEmpty()) return emptyList()
        return raw
            .filter { it.startMs >= 0L }
            .sortedBy { it.startMs }
            .distinctBy { it.startMs }
            .mapIndexed { idx, ch ->
                val t = ch.title.trim().replace('\n', ' ').ifEmpty { "Chapter ${idx + 1}" }
                VideoChapter(ch.startMs, t)
            }
    }

    // -------------------------------------------------------------------------
    // Sidecar fallback (.info.json, .chapters.txt, .ffmeta)
    // -------------------------------------------------------------------------

    private fun extractFromSidecars(videoFile: File): List<VideoChapter> {
        val dir = videoFile.parentFile ?: return emptyList()
        val base = videoFile.nameWithoutExtension

        val infoJson = File(dir, "$base.info.json")
        if (infoJson.exists() && infoJson.length() in 1..4_000_000) {
            runCatching {
                val root = JSONObject(infoJson.readText(StandardCharsets.UTF_8))
                val arr = root.optJSONArray("chapters") ?: return@runCatching emptyList<VideoChapter>()
                val list = ArrayList<VideoChapter>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val startSec = obj.optDouble("start_time", Double.NaN)
                    if (!startSec.isNaN() && startSec >= 0.0) {
                        list.add(VideoChapter((startSec * 1000.0).toLong(), obj.optString("title", "")))
                    }
                }
                if (list.isNotEmpty()) return list
            }
        }

        val txt = File(dir, "$base.chapters.txt")
        if (txt.exists() && txt.length() in 1..500_000) {
            val list = parseTextChapters(txt.readLines(StandardCharsets.UTF_8))
            if (list.isNotEmpty()) return list
        }

        val ffmeta = File(dir, "$base.ffmeta")
        if (ffmeta.exists() && ffmeta.length() in 1..500_000) {
            val list = parseFfmetaChapters(ffmeta.readLines(StandardCharsets.UTF_8))
            if (list.isNotEmpty()) return list
        }

        return emptyList()
    }

    private fun parseTextChapters(lines: List<String>): List<VideoChapter> {
        val regex = Regex("""^\s*(?:(\d+):)?(\d{1,2}):(\d{2})(?:[.,](\d{1,3}))?\s+(.*)$""")
        val out = ArrayList<VideoChapter>()
        for (line in lines) {
            val m = regex.find(line) ?: continue
            val h = m.groupValues[1].toLongOrNull() ?: 0L
            val min = m.groupValues[2].toLongOrNull() ?: 0L
            val sec = m.groupValues[3].toLongOrNull() ?: 0L
            val msRaw = m.groupValues[4]
            val ms = when (msRaw.length) {
                0 -> 0L
                1 -> (msRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (msRaw.toLongOrNull() ?: 0L) * 10L
                else -> msRaw.take(3).toLongOrNull() ?: 0L
            }
            val totalMs = ((h * 3600L) + (min * 60L) + sec) * 1000L + ms
            out.add(VideoChapter(totalMs, m.groupValues[5].trim()))
        }
        return out
    }

    private fun parseFfmetaChapters(lines: List<String>): List<VideoChapter> {
        val out = ArrayList<VideoChapter>()
        var inChapter = false
        var num = 1L
        var den = 1000L
        var start = -1L
        var title = ""
        fun flush() {
            if (inChapter && start >= 0L && den > 0L) {
                val ms = (start * num * 1000L) / den
                out.add(VideoChapter(ms, title))
            }
            inChapter = false
            num = 1L
            den = 1000L
            start = -1L
            title = ""
        }
        for (raw in lines) {
            val line = raw.trim()
            if (line == "[CHAPTER]") {
                flush()
                inChapter = true
            } else if (inChapter) {
                when {
                    line.startsWith("TIMEBASE=") -> {
                        val parts = line.substringAfter('=').split('/')
                        if (parts.size == 2) {
                            num = parts[0].toLongOrNull() ?: 1L
                            den = parts[1].toLongOrNull() ?: 1000L
                        }
                    }
                    line.startsWith("START=") -> start = line.substringAfter('=').toLongOrNull() ?: -1L
                    line.startsWith("title=") -> title = line.substringAfter('=').trim()
                }
            }
        }
        flush()
        return out
    }

    // -------------------------------------------------------------------------
    // Minimal seekable byte reader abstraction
    // -------------------------------------------------------------------------

    private interface SeekReader {
        val length: Long
        var position: Long
        fun readBytes(buf: ByteArray, offset: Int = 0, count: Int = buf.size): Int
        fun readUByte(): Int
    }

    private class RafReader(private val raf: RandomAccessFile, override val length: Long) : SeekReader {
        override var position: Long
            get() = raf.filePointer
            set(value) { raf.seek(value.coerceIn(0L, length)) }

        override fun readBytes(buf: ByteArray, offset: Int, count: Int): Int = raf.read(buf, offset, count)
        override fun readUByte(): Int = raf.read()
    }

    private class ChannelReader(private val ch: java.nio.channels.FileChannel, override val length: Long) : SeekReader {
        private val oneByte = java.nio.ByteBuffer.allocate(1)
        override var position: Long
            get() = ch.position()
            set(value) { ch.position(value.coerceIn(0L, length)) }

        override fun readBytes(buf: ByteArray, offset: Int, count: Int): Int {
            val bb = java.nio.ByteBuffer.wrap(buf, offset, count)
            var total = 0
            while (total < count) {
                val n = ch.read(bb)
                if (n <= 0) break
                total += n
            }
            return if (total == 0) -1 else total
        }

        override fun readUByte(): Int {
            oneByte.clear()
            val n = ch.read(oneByte)
            return if (n <= 0) -1 else oneByte.array()[0].toInt() and 0xFF
        }
    }

    // -------------------------------------------------------------------------
    // MKV / WebM (Matroska EBML) parser
    // -------------------------------------------------------------------------

    private fun parseMkvChapters(raf: RandomAccessFile, len: Long): List<VideoChapter> =
        parseMkvChapters(RafReader(raf, len))

    private fun parseMkvChapters(reader: SeekReader): List<VideoChapter> {
        val fileLen = reader.length
        reader.position = 0L

        val ebmlId = readVintId(reader)
        if (ebmlId != EBML_ID) return emptyList()
        val ebmlSize = readVintSize(reader)
        if (ebmlSize < 0L) return emptyList()
        reader.position = reader.position + ebmlSize

        val segId = readVintId(reader)
        if (segId != SEGMENT_ID) return emptyList()
        val segSize = readVintSize(reader)
        val segDataStart = reader.position
        val segEnd = if (segSize < 0L) fileLen else (segDataStart + segSize).coerceAtMost(fileLen)

        var chaptersOffset = -1L
        val seekHeads = ArrayList<Long>()
        val scanLimit = (segDataStart + 256L * 1024L).coerceAtMost(segEnd)
        var steps = 0

        while (reader.position < scanLimit && steps < 64) {
            steps++
            val elemStart = reader.position
            val id = readVintId(reader)
            if (id < 0L) break
            val size = readVintSize(reader)
            if (size < 0L) break
            val dataStart = reader.position
            val dataEnd = (dataStart + size).coerceAtMost(segEnd)

            when (id) {
                CHAPTERS_ID -> {
                    chaptersOffset = elemStart
                    break
                }
                SEEK_HEAD_ID -> {
                    if (size <= 64L * 1024L) {
                        val buf = ByteArray(size.toInt())
                        if (reader.readBytes(buf) == buf.size) {
                            val res = parseSeekHeadBytes(buf)
                            if (res.chaptersRelPos >= 0L) {
                                chaptersOffset = segDataStart + res.chaptersRelPos
                                break
                            }
                            for (pos in res.extraSeekHeadRelPos) {
                                seekHeads.add(segDataStart + pos)
                            }
                        }
                    }
                    reader.position = dataEnd
                }
                CLUSTER_ID -> break
                else -> reader.position = dataEnd
            }
        }

        // Follow secondary SeekHead if Chapters wasn't in the first SeekHead
        if (chaptersOffset < 0L) {
            for (shPos in seekHeads.take(2)) {
                if (shPos in segDataStart until segEnd) {
                    reader.position = shPos
                    if (readVintId(reader) == SEEK_HEAD_ID) {
                        val sz = readVintSize(reader)
                        if (sz in 1L..65536L) {
                            val buf = ByteArray(sz.toInt())
                            if (reader.readBytes(buf) == buf.size) {
                                val res = parseSeekHeadBytes(buf)
                                if (res.chaptersRelPos >= 0L) {
                                    chaptersOffset = segDataStart + res.chaptersRelPos
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }

        if (chaptersOffset < 0L || chaptersOffset >= fileLen) return emptyList()
        reader.position = chaptersOffset
        if (readVintId(reader) != CHAPTERS_ID) return emptyList()
        val chSize = readVintSize(reader)
        if (chSize <= 0L || chSize > MAX_CHAPTERS_READ_BYTES) return emptyList()
        val buf = ByteArray(chSize.toInt())
        val got = reader.readBytes(buf)
        if (got <= 0) return emptyList()
        return parseChaptersBytes(buf, 0, got)
    }

    private class SeekHeadResult(val chaptersRelPos: Long, val extraSeekHeadRelPos: List<Long>)

    private fun parseSeekHeadBytes(buf: ByteArray): SeekHeadResult {
        var pos = 0
        var chaptersRel = -1L
        val extraHeads = ArrayList<Long>()
        while (pos < buf.size) {
            val idRes = readBufVintId(buf, pos, buf.size) ?: break
            pos = idRes.nextPos
            val szRes = readBufVintSize(buf, pos, buf.size) ?: break
            pos = szRes.nextPos
            val end = (pos + szRes.value.toInt()).coerceAtMost(buf.size)
            if (idRes.value == SEEK_ID) {
                var p = pos
                var targetId = -1L
                var targetPos = -1L
                while (p < end) {
                    val sId = readBufVintId(buf, p, end) ?: break
                    p = sId.nextPos
                    val sSz = readBufVintSize(buf, p, end) ?: break
                    p = sSz.nextPos
                    val sEnd = (p + sSz.value.toInt()).coerceAtMost(end)
                    if (sId.value == SEEK_ELEMENT_ID) {
                        targetId = readBufUInt(buf, p, sEnd)
                    } else if (sId.value == SEEK_POSITION_ID) {
                        targetPos = readBufUInt(buf, p, sEnd)
                    }
                    p = sEnd
                }
                if (targetId == CHAPTERS_ID && targetPos >= 0L) {
                    chaptersRel = targetPos
                } else if (targetId == SEEK_HEAD_ID && targetPos >= 0L) {
                    extraHeads.add(targetPos)
                }
            }
            pos = end
        }
        return SeekHeadResult(chaptersRel, extraHeads)
    }

    private fun parseChaptersBytes(buf: ByteArray, start: Int, end: Int): List<VideoChapter> {
        val out = ArrayList<VideoChapter>()
        var pos = start
        while (pos < end) {
            val id = readBufVintId(buf, pos, end) ?: break
            pos = id.nextPos
            val sz = readBufVintSize(buf, pos, end) ?: break
            pos = sz.nextPos
            val elemEnd = (pos + sz.value.toInt()).coerceAtMost(end)
            if (id.value == EDITION_ENTRY_ID) {
                parseEditionBytes(buf, pos, elemEnd, out)
                if (out.isNotEmpty()) break // Prefer the first valid edition
            }
            pos = elemEnd
        }
        return out
    }

    private fun parseEditionBytes(buf: ByteArray, start: Int, end: Int, out: MutableList<VideoChapter>) {
        var pos = start
        while (pos < end) {
            val id = readBufVintId(buf, pos, end) ?: break
            pos = id.nextPos
            val sz = readBufVintSize(buf, pos, end) ?: break
            pos = sz.nextPos
            val elemEnd = (pos + sz.value.toInt()).coerceAtMost(end)
            if (id.value == CHAPTER_ATOM_ID) {
                parseChapterAtomBytes(buf, pos, elemEnd, out)
            }
            pos = elemEnd
        }
    }

    private fun parseChapterAtomBytes(buf: ByteArray, start: Int, end: Int, out: MutableList<VideoChapter>) {
        var pos = start
        var startNs = -1L
        var title = ""
        while (pos < end) {
            val id = readBufVintId(buf, pos, end) ?: break
            pos = id.nextPos
            val sz = readBufVintSize(buf, pos, end) ?: break
            pos = sz.nextPos
            val elemEnd = (pos + sz.value.toInt()).coerceAtMost(end)
            when (id.value) {
                CHAPTER_TIME_START_ID -> startNs = readBufUInt(buf, pos, elemEnd)
                CHAPTER_DISPLAY_ID -> {
                    val t = parseChapterDisplayBytes(buf, pos, elemEnd)
                    if (t.isNotEmpty() && title.isEmpty()) title = t
                }
            }
            pos = elemEnd
        }
        if (startNs >= 0L) {
            out.add(VideoChapter(startNs / 1_000_000L, title))
        }
    }

    private fun parseChapterDisplayBytes(buf: ByteArray, start: Int, end: Int): String {
        var pos = start
        while (pos < end) {
            val id = readBufVintId(buf, pos, end) ?: break
            pos = id.nextPos
            val sz = readBufVintSize(buf, pos, end) ?: break
            pos = sz.nextPos
            val elemEnd = (pos + sz.value.toInt()).coerceAtMost(end)
            if (id.value == CHAP_STRING_ID && elemEnd > pos) {
                return String(buf, pos, elemEnd - pos, StandardCharsets.UTF_8)
            }
            pos = elemEnd
        }
        return ""
    }

    private fun readVintId(reader: SeekReader): Long {
        val first = reader.readUByte()
        if (first <= 0) return -1L
        var mask = 0x80
        var len = 1
        while (len <= 4 && (first and mask) == 0) {
            mask = mask shr 1
            len++
        }
        if (len > 4) return -1L
        var value = first.toLong()
        for (i in 1 until len) {
            val b = reader.readUByte()
            if (b < 0) return -1L
            value = (value shl 8) or b.toLong()
        }
        return value
    }

    private fun readVintSize(reader: SeekReader): Long {
        val first = reader.readUByte()
        if (first <= 0) return -1L
        var mask = 0x80
        var len = 1
        while (len <= 8 && (first and mask) == 0) {
            mask = mask shr 1
            len++
        }
        if (len > 8) return -1L
        var value = (first and (mask - 1)).toLong()
        var allOnes = value == (mask - 1).toLong()
        for (i in 1 until len) {
            val b = reader.readUByte()
            if (b < 0) return -1L
            value = (value shl 8) or b.toLong()
            if (b != 0xFF) allOnes = false
        }
        return if (allOnes) -1L else value
    }

    private data class VintRes(val value: Long, val nextPos: Int)

    private fun readBufVintId(buf: ByteArray, pos: Int, end: Int): VintRes? {
        if (pos >= end) return null
        val first = buf[pos].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var len = 1
        while (len <= 4 && (first and mask) == 0) {
            mask = mask shr 1
            len++
        }
        if (len > 4 || pos + len > end) return null
        var v = first.toLong()
        for (i in 1 until len) {
            v = (v shl 8) or (buf[pos + i].toInt() and 0xFF).toLong()
        }
        return VintRes(v, pos + len)
    }

    private fun readBufVintSize(buf: ByteArray, pos: Int, end: Int): VintRes? {
        if (pos >= end) return null
        val first = buf[pos].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var len = 1
        while (len <= 8 && (first and mask) == 0) {
            mask = mask shr 1
            len++
        }
        if (len > 8 || pos + len > end) return null
        var v = (first and (mask - 1)).toLong()
        for (i in 1 until len) {
            v = (v shl 8) or (buf[pos + i].toInt() and 0xFF).toLong()
        }
        return VintRes(v, pos + len)
    }

    private fun readBufUInt(buf: ByteArray, start: Int, end: Int): Long {
        var v = 0L
        for (i in start until end) {
            v = (v shl 8) or (buf[i].toInt() and 0xFF).toLong()
        }
        return v
    }

    // -------------------------------------------------------------------------
    // MP4 / M4V / MOV (`moov/udta/chpl` Nero chapters) parser
    // -------------------------------------------------------------------------

    private fun parseMp4Chapters(raf: RandomAccessFile, len: Long): List<VideoChapter> =
        parseMp4Chapters(RafReader(raf, len))

    private fun parseMp4Chapters(reader: SeekReader): List<VideoChapter> {
        val fileLen = reader.length
        val hdr = ByteArray(16)
        reader.position = 0L
        while (reader.position + 8L <= fileLen) {
            val boxStart = reader.position
            if (reader.readBytes(hdr, 0, 8) < 8) break
            var size = readU32BE(hdr, 0)
            val type = String(hdr, 4, 4, StandardCharsets.ISO_8859_1)
            var headerSize = 8L
            if (size == 1L) {
                if (reader.readBytes(hdr, 8, 8) < 8) break
                size = readI64BE(hdr, 8)
                headerSize = 16L
            } else if (size == 0L) {
                size = fileLen - boxStart
            }
            if (size < headerSize) break
            val boxEnd = (boxStart + size).coerceAtMost(fileLen)
            if (type == "moov") {
                val payloadSize = boxEnd - (boxStart + headerSize)
                if (payloadSize in 8..MAX_MOOV_SCAN_BYTES) {
                    val buf = ByteArray(payloadSize.toInt())
                    if (reader.readBytes(buf) == buf.size) {
                        return findChplInBox(buf, 0, buf.size)
                    }
                }
                break
            }
            reader.position = boxEnd
        }
        return emptyList()
    }

    private fun findChplInBox(buf: ByteArray, start: Int, end: Int): List<VideoChapter> {
        var pos = start
        while (pos + 8 <= end) {
            var size = readU32BE(buf, pos)
            val type = String(buf, pos + 4, 4, StandardCharsets.ISO_8859_1)
            var hdrSize = 8
            if (size == 1L && pos + 16 <= end) {
                size = readI64BE(buf, pos + 8)
                hdrSize = 16
            } else if (size == 0L) {
                size = (end - pos).toLong()
            }
            if (size < hdrSize) break
            val boxEnd = (pos + size.toInt()).coerceAtMost(end)
            val dataStart = pos + hdrSize
            when (type) {
                "udta" -> {
                    val found = findChplInBox(buf, dataStart, boxEnd)
                    if (found.isNotEmpty()) return found
                }
                "chpl" -> {
                    val parsed = parseChplAtom(buf, dataStart, boxEnd)
                    if (parsed.isNotEmpty()) return parsed
                }
            }
            pos = boxEnd
        }
        return emptyList()
    }

    private fun parseChplAtom(buf: ByteArray, start: Int, end: Int): List<VideoChapter> {
        if (start + 5 > end) return emptyList()
        val version = buf[start].toInt() and 0xFF
        var pos = start + 4 // version(1) + flags(3)
        if (version == 1) {
            pos += 4 // reserved(4)
        }
        if (pos >= end) return emptyList()
        val count = buf[pos].toInt() and 0xFF
        pos++
        val out = ArrayList<VideoChapter>(count)
        for (i in 0 until count) {
            if (pos + 9 > end) break
            val time100ns = readI64BE(buf, pos)
            pos += 8
            val titleLen = buf[pos].toInt() and 0xFF
            pos++
            if (pos + titleLen > end) break
            val title = String(buf, pos, titleLen, StandardCharsets.UTF_8)
            pos += titleLen
            if (time100ns >= 0L) {
                out.add(VideoChapter(time100ns / 10_000L, title))
            }
        }
        return out
    }

    private fun readU32BE(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or
            ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or
            (b[off + 3].toLong() and 0xFF)

    private fun readI64BE(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 56) or
            ((b[off + 1].toLong() and 0xFF) shl 48) or
            ((b[off + 2].toLong() and 0xFF) shl 40) or
            ((b[off + 3].toLong() and 0xFF) shl 32) or
            ((b[off + 4].toLong() and 0xFF) shl 24) or
            ((b[off + 5].toLong() and 0xFF) shl 16) or
            ((b[off + 6].toLong() and 0xFF) shl 8) or
            (b[off + 7].toLong() and 0xFF)
}
