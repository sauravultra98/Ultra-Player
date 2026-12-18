package com.sauravultra.ultramx.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import com.sauravultra.ultramx.BuildConfig
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.OtaReleaseInfo
import com.sauravultra.ultramx.databinding.BottomSheetOtaBinding
import com.sauravultra.ultramx.ota.OtaCheckResult
import com.sauravultra.ultramx.ota.OtaUpdateManager
import com.sauravultra.ultramx.theme.ThemeEngine
import kotlinx.coroutines.launch
import java.io.File

class OtaBottomSheet(
    private val hostActivity: androidx.appcompat.app.AppCompatActivity,
    private val preloadedRelease: OtaReleaseInfo? = null
) : Dialog(hostActivity) {

    private lateinit var binding: BottomSheetOtaBinding
    private var availableRelease: OtaReleaseInfo? = preloadedRelease
    private var downloadedApk: File? = null
    private var isDownloading: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = BottomSheetOtaBinding.inflate(LayoutInflater.from(context))
        setContentView(binding.root)

        val d = context.resources.displayMetrics.density
        val palette = ThemeEngine.resolvePalette(context, UltraMxApp.instance.prefs)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.CENTER)
            val widthPx = (context.resources.displayMetrics.widthPixels * 0.90f)
                .toInt()
                .coerceAtMost((440 * d).toInt())
            setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val lp = attributes
            lp.dimAmount = if (palette.isDark) 0.48f else 0.34f
            val prefs = UltraMxApp.instance.prefs
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && prefs.popupMenuBlur > 0) {
                addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                lp.blurBehindRadius = (prefs.popupMenuBlur * 0.64f).toInt().coerceIn(28, 64)
            }
            attributes = lp
        }

        val topBg = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#181818") else Color.WHITE,
            if (palette.isDark) 222 else 238
        )
        val botBg = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#101010") else Color.parseColor("#F5F5F5"),
            if (palette.isDark) 212 else 228
        )
        val rim = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 105 else 240)
        binding.otaSheetRoot.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topBg, botBg)
        ).apply {
            cornerRadius = 24f * d
            setStroke((1.2f * d).toInt().coerceAtLeast(1), rim)
        }
        binding.otaSheetRoot.clipToOutline = true
        binding.otaSheetRoot.elevation = 18f * d

        binding.ivOtaIcon.apply {
            val sz = (40 * d).toInt()
            val pad = (9 * d).toInt()
            layoutParams = layoutParams.apply {
                width = sz
                height = sz
            }
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 44 else 26))
                setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(palette.primary, 130))
            }
            setColorFilter(palette.primary)
        }

        binding.tvOtaTitle.setTextColor(palette.textPrimary)
        binding.tvOtaMeta.setTextColor(palette.textSecondary)
        binding.tvOtaChangelog.apply {
            setTextColor(palette.textPrimary)
            movementMethod = ScrollingMovementMethod()
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 14 else 8))
                setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 28 else 16))
            }
        }
        binding.tvOtaProgressLabel.setTextColor(palette.textSecondary)

        val trackColor = ColorUtils.setAlphaComponent(palette.textPrimary, 42)
        binding.progressOta.progressDrawable = ThemeEngine.createProgressDrawable(
            d,
            8,
            palette.primary,
            trackColor
        )
        binding.progressOta.indeterminateTintList = android.content.res.ColorStateList.valueOf(palette.primary)

        binding.btnOtaClose.apply {
            setTextColor(palette.textSecondary)
            cornerRadius = (999 * d).toInt()
        }
        binding.btnOtaAction.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(palette.primary)
            setTextColor(Color.WHITE)
            cornerRadius = (999 * d).toInt()
            elevation = 4f * d
        }

        binding.btnOtaClose.setOnClickListener {
            if (!isDownloading) dismiss()
        }
        binding.btnOtaAction.setOnClickListener {
            val apk = downloadedApk
            val rel = availableRelease
            if (apk != null && apk.exists()) {
                triggerInstall(apk)
            } else if (rel != null) {
                startDownload(rel)
            }
        }

        if (preloadedRelease != null) {
            showUpdateAvailable(preloadedRelease)
        } else {
            runCheck()
        }
    }

    private fun runCheck() {
        binding.progressOta.visibility = View.VISIBLE
        binding.progressOta.isIndeterminate = true
        binding.btnOtaAction.isEnabled = false
        hostActivity.lifecycleScope.launch {
            when (val res = OtaUpdateManager.checkForUpdates()) {
                is OtaCheckResult.UpdateAvailable -> showUpdateAvailable(res.release)
                is OtaCheckResult.UpToDate -> {
                    binding.progressOta.visibility = View.GONE
                    binding.tvOtaTitle.text = "You're up to date (v${res.currentVersionName})"
                    binding.tvOtaMeta.text = "GitHub Releases • Latest build installed"
                    binding.tvOtaChangelog.text = res.remote?.changelog?.ifBlank {
                        "No newer release available."
                    } ?: "No newer release available."
                    binding.btnOtaAction.visibility = View.GONE
                }
                is OtaCheckResult.Error -> {
                    binding.progressOta.visibility = View.GONE
                    binding.tvOtaTitle.text = "Update Check Failed"
                    binding.tvOtaMeta.text = "Installed: v${BuildConfig.VERSION_NAME}"
                    binding.tvOtaChangelog.text = res.message
                    binding.btnOtaAction.text = "Retry"
                    binding.btnOtaAction.isEnabled = true
                    binding.btnOtaAction.setOnClickListener { runCheck() }
                }
            }
        }
    }

    private fun showUpdateAvailable(release: OtaReleaseInfo) {
        availableRelease = release
        binding.progressOta.visibility = View.GONE
        binding.tvOtaTitle.text = "Update Available: v${release.versionName}"
        binding.tvOtaMeta.text = "${release.apkName} • ${release.publishedAt.take(10)}"
        binding.tvOtaChangelog.text = release.changelog.ifBlank { "Bug fixes and improvements." }
        binding.btnOtaAction.visibility = View.VISIBLE
        binding.btnOtaAction.text = "Download Update"
        binding.btnOtaAction.isEnabled = true
    }

    private fun startDownload(release: OtaReleaseInfo) {
        isDownloading = true
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        binding.btnOtaClose.isEnabled = false
        binding.btnOtaAction.isEnabled = false
        binding.btnOtaAction.text = "Downloading…"
        binding.progressOta.visibility = View.VISIBLE
        binding.progressOta.isIndeterminate = false
        binding.progressOta.progress = 0
        binding.tvOtaProgressLabel.visibility = View.VISIBLE
        binding.tvOtaProgressLabel.text = "Starting download…"

        hostActivity.lifecycleScope.launch {
            val result = OtaUpdateManager.downloadApk(context, release) { downloaded, total ->
                val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                binding.progressOta.progress = pct
                val dlText = MediaScanner.formatSize(downloaded)
                val totalText = if (total > 0) MediaScanner.formatSize(total) else "?"
                binding.tvOtaProgressLabel.text = "$dlText / $totalText ($pct%)"
            }
            isDownloading = false
            setCancelable(true)
            setCanceledOnTouchOutside(true)
            binding.btnOtaClose.isEnabled = true

            result.onSuccess { file ->
                downloadedApk = file
                binding.progressOta.progress = 100
                binding.tvOtaProgressLabel.text = "Ready: ${file.name}"
                binding.btnOtaAction.text = "Install Now"
                binding.btnOtaAction.isEnabled = true
                triggerInstall(file)
            }.onFailure { err ->
                binding.progressOta.visibility = View.GONE
                binding.tvOtaProgressLabel.text = "Download failed"
                binding.btnOtaAction.text = "Retry Download"
                binding.btnOtaAction.isEnabled = true
                Toast.makeText(context, err.localizedMessage ?: "Download failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun triggerInstall(apkFile: File) {
        if (!OtaUpdateManager.canRequestPackageInstalls(context)) {
            Toast.makeText(context, "Allow installing unknown apps for UltraMx Player, then tap Install Now.", Toast.LENGTH_LONG).show()
            context.startActivity(OtaUpdateManager.buildInstallPermissionIntent(context))
            return
        }
        OtaUpdateManager.installApk(context, apkFile)
    }
}
