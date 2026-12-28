package com.example.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object ShareHelper {

    fun copyToClipboard(context: Context, text: String, label: String = "محتوى المسح") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String, title: String = "مشاركة النتيجة") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String = "مشاركة الملف") {
        if (!file.exists()) {
            Toast.makeText(context, "تعذّر العثور على الملف", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "تعذّرت مشاركة الملف", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareImage(context: Context, imagePath: String, title: String = "مشاركة لقطة الفحص") {
        if (imagePath.isBlank()) {
            Toast.makeText(context, "لا توجد صورة صالحة للمشاركة", Toast.LENGTH_SHORT).show()
            return
        }
        shareFile(context, File(imagePath), "image/jpeg", title)
    }

    fun openUri(context: Context, rawUri: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "لا يوجد تطبيق متاح لفتح هذا الرابط", Toast.LENGTH_SHORT).show()
        }
    }

    fun openAppSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun vibratePulse(context: Context, durationMs: Long = 55L) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            }
        }
    }

    @Volatile
    private var cachedToneGenerator: ToneGenerator? = null

    fun playAlertTone() {
        runCatching {
            val tone = cachedToneGenerator ?: synchronized(this) {
                cachedToneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65).also {
                    cachedToneGenerator = it
                }
            }
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
        }
    }
}
