package com.sauravultra.ultramx.data

import android.os.Build
import android.os.Environment
import java.io.File
import java.util.Locale

/**
 * Finds videos on the storage that Android's media list does not have (yet), above all ones still being downloaded.
 * Browsers and download apps give those a temporary name, such as "Film.mkv.crdownload" or ".pending-1700000000-Film.mkv".
 */
internal object UnfinishedVideos {

    /** Put in front of the title of a file that still has its temporary name. */
    const val MARK = "⬇ "

    class Found(val file: File, val name: String, val unfinished: Boolean)

    val videoExts = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "flv", "ts", "3gp", "wmv", "mpg", "mpeg")
    private val tempExts = setOf(
        "part", "partial", "crdownload", "download", "opdownload", "tmp", "temp", "!ut", "!qb", "td", "xltd", "filepart", "dltemp"
    )
    private val pending = Regex("^\\.pending-\\d+-")

    /** Temporary names are only visible to apps with "All files access" since Android 11. */
    fun canSeeAll(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
        // Android's check crashes while no storage is mounted.
        runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)

    private fun ext(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    /** The name the video will have once it is finished, or null when [fileName] is not a temporary name. */
    fun finalName(fileName: String): String? {
        val isPending = pending.containsMatchIn(fileName)
        val name = fileName.replace(pending, "")
        if (name.startsWith(".")) return null
        val base = name.substringBeforeLast('.', "")
        return when {
            ext(name) in videoExts -> if (isPending) name else null
            ext(base) in videoExts -> base
            ext(name) in tempExts && base.isNotBlank() -> base
            else -> null
        }
    }

    /** Looks at the first bytes, which also tells whether there is anything to play yet. */
    fun startsLikeVideo(file: File): Boolean = runCatching {
        val b = ByteArray(12)
        val n = file.inputStream().use { it.read(b) }
        fun text(from: Int, to: Int) = String(b, from, to - from, Charsets.ISO_8859_1)
        n == b.size && (
            (b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()) ||
                (text(4, 8) == "ftyp" && text(8, 11) !in setOf("M4A", "M4B", "hei", "avi", "mif")) ||
                (text(0, 4) == "RIFF" && text(8, 11) == "AVI") ||
                text(0, 3) == "FLV"
            )
    }.getOrDefault(false)

    private fun check(file: File): Found? {
        val name = file.name
        finalName(name)?.let { return if (startsLikeVideo(file)) Found(file, it, true) else null }
        if (name.startsWith(".") || ext(name) !in videoExts) return null
        // ".ts" is also used for program code.
        val size = file.length()
        return if (size > 0L && (ext(name) != "ts" || size > 1_000_000L)) Found(file, name, false) else null
    }

    private fun walk(dir: File, depth: Int, everywhere: Boolean, seen: MutableSet<String>, out: MutableList<Found>) {
        val files = dir.listFiles() ?: return
        if (everywhere && files.any { it.name == ".nomedia" }) return
        for (f in files) {
            if (f.isDirectory) {
                if (depth > 1 && !f.name.startsWith(".")) walk(f, depth - 1, everywhere, seen, out)
            } else if (seen.add(f.absolutePath)) {
                check(f)?.let(out::add)
            }
        }
    }

    /** Download and Movies always; with access to all files the whole storage except the apps' own folders. */
    fun find(storage: File = Environment.getExternalStorageDirectory(), all: Boolean = canSeeAll()): List<Found> {
        val out = mutableListOf<Found>()
        val seen = HashSet<String>()
        for (name in listOf(Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_MOVIES)) {
            runCatching { walk(File(storage, name), if (all) 6 else 3, false, seen, out) }
        }
        if (all) {
            storage.listFiles()?.filter {
                it.isDirectory && !it.name.startsWith(".") &&
                    it.name !in setOf("Android", Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_MOVIES)
            }?.forEach { runCatching { walk(it, 5, true, seen, out) } }
        }
        return out
    }
}
