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
    private val durationUsVal: Long,
    private val onSeekResolved: ((requestedMs: Long, resolvedMs: Long, offset: Long) -> Unit)? = null
) : SeekMap {

    private val fileLen: Long = file.length()
    private val timecodeScaleNs: Long by lazy { readTimecodeScaleNs() }
    private val clusterCache = TreeMap<Long, Long>() // timeUs -> byteOffset

    override fun isSeekable(): Boolean = fileLen > 0L && durationUsVal > 0L

    override fun getDurationUs(): Long = durationUsVal

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (!isSeekable) return SeekMap.SeekPoints(SeekPoint.START)
        val clampedUs = timeUs.coerceIn(0L, durationUsVal)
        if (clampedUs < 1_500_000L) {
            val first = findFirstCluster() ?: SeekPoint.START
            onSeekResolved?.invoke(clampedUs / 1000L, first.timeUs / 1000L, first.position)
            return SeekMap.SeekPoints(first)
        }

        synchronized(clusterCache) {
            clusterCache.floorEntry(clampedUs)?.let { floor ->
                if (clampedUs - floor.key <= 1_500_000L) {
                    val pt = SeekPoint(floor.key, floor.value)
                    onSeekResolved?.invoke(clampedUs / 1000L, pt.timeUs / 1000L, pt.position)
                    return SeekMap.SeekPoints(pt)
                }
            }
        }

        var loPos = 0L
        var loTime = 0L
        var hiPos = (fileLen - 16L).coerceAtLeast(0L)
        var hiTime = durationUsVal

        synchronized(clusterCache) {
            clusterCache.floorEntry(clampedUs)?.let {
                loTime = it.key
                loPos = it.value
            }
            clusterCache.ceilingEntry(clampedUs)?.let {
                if (it.value > loPos) {
                    hiTime = it.key
                    hiPos = it.value
                }
            }
        }

        var lastEst = -1L
        try {
            RandomAccessFile(file, "r").use { raf ->
                val smallBuf = ByteArray(1024 * 1024)
                var largeBuf: ByteArray? = null

                for (step in 0 until 12) {
                    val timeSpan = (hiTime - loTime).coerceAtLeast(1L)
                    val frac = ((clampedUs - loTime).toDouble() / timeSpan.toDouble()).coerceIn(0.0, 1.0)
                    var est = (loPos + (frac * (hiPos - loPos))).toLong().coerceIn(loPos, hiPos)
                    if (lastEst >= 0L && kotlin.math.abs(est - lastEst) < 64 * 1024L) {
                        est = loPos + (hiPos - loPos) / 2L
                    }
                    lastEst = est

                    val found = findBestClusterInWindow(raf, smallBuf, est, clampedUs, smallBuf.size)
                        ?: run {
                            val lb = largeBuf ?: ByteArray(4 * 1024 * 1024).also { largeBuf = it }
                            findBestClusterInWindow(raf, lb, est, clampedUs, lb.size)
                        }

                    if (found == null) {
                        // Likely hit an undownloaded 0x00 region in a pre-allocated file: search earlier offsets
                        val nextHi = (est - 4 * 1024 * 1024L).coerceAtLeast(loPos)
                        if (nextHi >= hiPos || hiPos - loPos <= 1024 * 1024L) break
                        hiPos = nextHi
                        continue
                    }

                    // Stop early only once we have a cached floor within 2s of target
                    val cachedFloor = synchronized(clusterCache) { clusterCache.floorEntry(clampedUs) }
                    if (cachedFloor != null && clampedUs - cachedFloor.key <= 2_000_000L) {
                        break
                    }

                    val diff = found.timeUs - clampedUs
                    if (diff < 0L) {
                        if (found.position >= loPos) {
                            loPos = (found.position + 1024L).coerceAtMost(hiPos)
                            loTime = found.timeUs
                        } else {
                            break
                        }
                    } else {
                        if (found.position <= hiPos) {
                            hiPos = (found.position - 1024L).coerceAtLeast(loPos)
                            hiTime = found.timeUs
                        } else {
                            break
                        }
                    }
                    if (loPos >= hiPos) break
                }
            }
        } catch (_: Exception) {
        }

        val (floorPt, ceilPt) = synchronized(clusterCache) {
            val floor = clusterCache.floorEntry(clampedUs)?.let { SeekPoint(it.key, it.value) }
            val ceil = clusterCache.ceilingEntry(clampedUs)?.let { SeekPoint(it.key, it.value) }
            floor to ceil
        }

        var firstPt = floorPt ?: findFirstCluster() ?: SeekPoint.START
        // Guard against VBR/sparse-cluster stalls where binary search leaves firstPt far behind
        // (e.g. 219s behind -> ExoPlayer silently decodes 5000+ frames causing a 7.5s startup freeze).
        if (clampedUs - firstPt.timeUs > 15_000_000L && firstPt.position < fileLen - 1024L * 1024L) {
            try {
                RandomAccessFile(file, "r").use { raf ->
                    val hopBuf = ByteArray(2 * 1024 * 1024)
                    var scanPos = firstPt.position + (4 * 1024 * 1024L)
                    var maxHops = 16
                    while (scanPos < fileLen - 64L && maxHops-- > 0) {
                        val hit = findBestClusterInWindow(raf, hopBuf, scanPos, clampedUs, hopBuf.size)
                        val updatedFloor = synchronized(clusterCache) { clusterCache.floorEntry(clampedUs) }
                        if (updatedFloor != null && updatedFloor.key > firstPt.timeUs) {
                            firstPt = SeekPoint(updatedFloor.key, updatedFloor.value)
                        }
                        if (clampedUs - firstPt.timeUs <= 10_000_000L) break
                        if (hit != null && hit.timeUs > clampedUs) {
                            // Crossed target: binary-probe halfway back once
                            val midPos = (firstPt.position + hit.position) / 2L
                            findBestClusterInWindow(raf, hopBuf, midPos, clampedUs, hopBuf.size)
                            val finalFloor = synchronized(clusterCache) { clusterCache.floorEntry(clampedUs) }
                            if (finalFloor != null && finalFloor.key > firstPt.timeUs) {
                                firstPt = SeekPoint(finalFloor.key, finalFloor.value)
                            }
                            break
                        }
                        scanPos += (12 * 1024 * 1024L)
                    }
                }
            } catch (_: Exception) {
            }
        }
        val secondPt = synchronized(clusterCache) {
            clusterCache.ceilingEntry(clampedUs)?.let { SeekPoint(it.key, it.value) }
        } ?: ceilPt ?: firstPt
        onSeekResolved?.invoke(clampedUs / 1000L, firstPt.timeUs / 1000L, firstPt.position)
        return if (secondPt.timeUs != firstPt.timeUs) {
            SeekMap.SeekPoints(firstPt, secondPt)
        } else {
            SeekMap.SeekPoints(firstPt)
        }
    }

    private fun findFirstCluster(): SeekPoint? {
        if (fileLen < 16L) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(minOf(512 * 1024L, fileLen).toInt())
                findBestClusterInWindow(raf, buf, 0L, 0L, buf.size)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun findBestClusterInWindow(
        raf: RandomAccessFile,
        buf: ByteArray,
        approxOffset: Long,
        targetUs: Long,
        maxWindowBytes: Int
    ): SeekPoint? {
        if (fileLen < 16L) return null
        val start = (approxOffset - maxWindowBytes / 2L).coerceIn(0L, fileLen - 16L)
        val len = minOf(maxWindowBytes.toLong(), fileLen - start, buf.size.toLong()).toInt()
        if (len < 16) return null

        try {
            raf.seek(start)
            raf.readFully(buf, 0, len)
        } catch (_: Exception) {
            return null
        }

        var bestInWindow: SeekPoint? = null
        var bestDiff = Long.MAX_VALUE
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
                        val pos = start + i
                        synchronized(clusterCache) { clusterCache[timeUs] = pos }
                        val diff = kotlin.math.abs(timeUs - targetUs)
                        if (diff < bestDiff) {
                            bestDiff = diff
                            bestInWindow = SeekPoint(timeUs, pos)
                        }
                    }
                }
            }
            i++
        }
        return bestInWindow
    }

    private fun parseClusterHeader(buf: ByteArray, offset: Int): Long? {
        var idx = offset + 4
        if (idx >= buf.size) return null
        val sizeVintLen = vintLength(buf[idx].toInt() and 0xFF)
        if (sizeVintLen <= 0 || idx + sizeVintLen + 2 >= buf.size) return null
        idx += sizeVintLen

        // Walk up to 4 child elements in case CRC-32 (0xBF), Void (0xEC), Position (0xA7), or PrevSize (0xAB) precedes Timecode (0xE7)
        for (attempt in 0 until 4) {
            if (idx + 2 >= buf.size) return null
            val childId = buf[idx].toInt() and 0xFF
            if (childId == 0xE7) {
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
            if (childId == 0xBF || childId == 0xEC || childId == 0xA7 || childId == 0xAB) {
                idx++
                val szFirst = buf[idx].toInt() and 0xFF
                val szLen = vintLength(szFirst)
                if (szLen <= 0 || idx + szLen > buf.size) return null
                val mask = 0xFF ushr szLen
                var childSize = (szFirst and mask).toLong()
                for (b in 1 until szLen) {
                    childSize = (childSize shl 8) or (buf[idx + b].toInt() and 0xFF).toLong()
                }
                if (childSize < 0L || childSize > 4096L || idx + szLen + childSize.toInt() > buf.size) return null
                idx += szLen + childSize.toInt()
            } else {
                return null
            }
        }
        return null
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
