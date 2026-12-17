package com.sauravultra.ultramx.player

import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import java.io.File
import java.io.RandomAccessFile
import java.util.TreeMap

/**
 * Fallback SeekMap for unindexed Matroska/WebM files (missing Cues).
 * Locates real EBML Cluster headers (0x1F 0x43 0xB6 0x75) + Timecode (0xE7)
 * so MatroskaExtractor can seek cleanly to Cluster boundaries without ParserException.
 */
class MkvClusterSeekMap(
    private val file: File,
    private val durationUsVal: Long
) : SeekMap {

    private val fileLen: Long = file.length()
    private val timecodeScaleNs: Long by lazy { readTimecodeScaleNs() }
    private val clusterCache = TreeMap<Long, Long>() // timeUs -> byteOffset

    override fun isSeekable(): Boolean = fileLen > 0L && durationUsVal > 0L

    override fun getDurationUs(): Long = durationUsVal

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (!isSeekable) return SeekMap.SeekPoints(SeekPoint.START)
        val clampedUs = timeUs.coerceIn(0L, durationUsVal)
        if (clampedUs < 1500_000L) {
            findFirstCluster()?.let { return SeekMap.SeekPoints(it) }
            return SeekMap.SeekPoints(SeekPoint.START)
        }

        synchronized(clusterCache) {
            clusterCache.floorEntry(clampedUs)?.let { floor ->
                if (clampedUs - floor.key <= 8_000_000L) {
                    return SeekMap.SeekPoints(SeekPoint(floor.key, floor.value))
                }
            }
        }

        var lo = 0L
        var hi = (fileLen - 16L).coerceAtLeast(0L)
        var est = ((clampedUs.toDouble() / durationUsVal.toDouble()) * fileLen).toLong().coerceIn(lo, hi)
        var bestPoint: SeekPoint? = null

        repeat(6) {
            val found = findClusterNear(est, 2 * 1024 * 1024)
                ?: findClusterNear(est, 8 * 1024 * 1024)
                ?: return@repeat
            synchronized(clusterCache) { clusterCache[found.timeUs] = found.position }
            if (bestPoint == null ||
                kotlin.math.abs(found.timeUs - clampedUs) < kotlin.math.abs(bestPoint!!.timeUs - clampedUs)
            ) {
                bestPoint = found
            }
            val diff = found.timeUs - clampedUs
            if (kotlin.math.abs(diff) <= 6_000_000L) {
                return SeekMap.SeekPoints(found)
            }
            if (diff < 0L) {
                lo = (found.position + 1024L).coerceAtMost(hi)
            } else {
                hi = (found.position - 1024L).coerceAtLeast(lo)
            }
            if (lo >= hi) return@repeat
            est = lo + (hi - lo) / 2L
        }

        if (bestPoint != null) {
            return SeekMap.SeekPoints(bestPoint!!)
        }
        synchronized(clusterCache) {
            clusterCache.floorEntry(clampedUs)?.let {
                return SeekMap.SeekPoints(SeekPoint(it.key, it.value))
            }
        }
        return findFirstCluster()?.let { SeekMap.SeekPoints(it) } ?: SeekMap.SeekPoints(SeekPoint.START)
    }

    private fun findFirstCluster(): SeekPoint? = findClusterNear(0L, maxWindowBytes = 512 * 1024)

    private fun findClusterNear(approxOffset: Long, maxWindowBytes: Int = 2 * 1024 * 1024): SeekPoint? {
        if (fileLen < 16L) return null
        val start = (approxOffset - maxWindowBytes / 4L).coerceIn(0L, fileLen - 16L)
        val len = minOf(maxWindowBytes.toLong(), fileLen - start).toInt()
        if (len < 16) return null

        val buf = ByteArray(len)
        try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                raf.readFully(buf)
            }
        } catch (_: Exception) {
            return null
        }

        var i = 0
        while (i <= len - 12) {
            if (buf[i] == 0x1F.toByte() &&
                buf[i + 1] == 0x43.toByte() &&
                buf[i + 2] == 0xB6.toByte() &&
                buf[i + 3] == 0x75.toByte()
            ) {
                val parsed = parseClusterHeader(buf, i)
                if (parsed != null) {
                    val timeUs = (parsed * timecodeScaleNs) / 1000L
                    if (timeUs in 0L..(durationUsVal + 60_000_000L)) {
                        return SeekPoint(timeUs, start + i)
                    }
                }
            }
            i++
        }
        return null
    }

    private fun parseClusterHeader(buf: ByteArray, offset: Int): Long? {
        var idx = offset + 4
        if (idx >= buf.size) return null
        val sizeVintLen = vintLength(buf[idx].toInt() and 0xFF)
        if (sizeVintLen <= 0 || idx + sizeVintLen + 2 >= buf.size) return null
        idx += sizeVintLen

        // First child inside Cluster should be Timecode (0xE7)
        if ((buf[idx].toInt() and 0xFF) != 0xE7) return null
        idx++
        val tcSizeByte = buf[idx].toInt() and 0xFF
        val tcSizeLen = vintLength(tcSizeByte)
        if (tcSizeLen != 1) return null
        val dataLen = tcSizeByte and 0x7F
        if (dataLen !in 1..8 || idx + 1 + dataLen > buf.size) return null
        idx++

        var tc = 0L
        for (b in 0 until dataLen) {
            tc = (tc shl 8) or (buf[idx + b].toInt() and 0xFF).toLong()
        }
        return tc
    }

    private fun readTimecodeScaleNs(): Long {
        val len = minOf(64 * 1024L, fileLen).toInt()
        if (len < 16) return 1_000_000L
        val buf = ByteArray(len)
        try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(0L)
                raf.readFully(buf)
            }
            for (i in 0..len - 10) {
                if ((buf[i].toInt() and 0xFF) == 0x2A &&
                    (buf[i + 1].toInt() and 0xFF) == 0xD7 &&
                    (buf[i + 2].toInt() and 0xFF) == 0xB1
                ) {
                    val szByte = buf[i + 3].toInt() and 0xFF
                    if (vintLength(szByte) == 1) {
                        val dLen = szByte and 0x7F
                        if (dLen in 1..8 && i + 4 + dLen <= len) {
                            var scale = 0L
                            for (b in 0 until dLen) {
                                scale = (scale shl 8) or (buf[i + 4 + b].toInt() and 0xFF).toLong()
                            }
                            if (scale in 1_000L..1_000_000_000L) return scale
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return 1_000_000L
    }

    private fun vintLength(firstByte: Int): Int {
        if (firstByte == 0) return 0
        var mask = 0x80
        for (len in 1..8) {
            if ((firstByte and mask) != 0) return len
            mask = mask shr 1
        }
        return 0
    }
}
