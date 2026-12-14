package com.example.myappcloner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream
import java.io.File

data class FakeCameraSettings(
    val enabled: Boolean = false,
    val useOriginalFile: Boolean = false,
    val rotationDegrees: Int = 0,
    val flipHorizontally: Boolean = false,
    val resizePicture: Boolean = false,
    val imagePath: String = ""
)

object FakeCameraConfig {
    private const val PREFS_NAME = "fake_camera_prefs"

    fun save(context: Context, settings: FakeCameraSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", settings.enabled)
            .putBoolean("useOriginalFile", settings.useOriginalFile)
            .putInt("rotationDegrees", settings.rotationDegrees)
            .putBoolean("flipHorizontally", settings.flipHorizontally)
            .putBoolean("resizePicture", settings.resizePicture)
            .putString("imagePath", settings.imagePath)
            .apply()
    }

    fun load(context: Context): FakeCameraSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return FakeCameraSettings(
            enabled = prefs.getBoolean("enabled", false),
            useOriginalFile = prefs.getBoolean("useOriginalFile", false),
            rotationDegrees = prefs.getInt("rotationDegrees", 0),
            flipHorizontally = prefs.getBoolean("flipHorizontally", false),
            resizePicture = prefs.getBoolean("resizePicture", false),
            imagePath = prefs.getString("imagePath", "") ?: ""
        )
    }

    fun buildProcessedJpegBytes(context: Context): ByteArray? {
        val cfg = load(context)
        if (!cfg.enabled || cfg.imagePath.isEmpty()) return null
        val file = File(cfg.imagePath)
        if (!file.exists()) return null

        if (cfg.useOriginalFile) {
            return file.readBytes()
        }

        val originalBitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val matrix = Matrix()

        if (cfg.rotationDegrees != 0) {
            matrix.postRotate(cfg.rotationDegrees.toFloat())
        }
        if (cfg.flipHorizontally) {
            matrix.postScale(-1f, 1f, originalBitmap.width / 2f, originalBitmap.height / 2f)
        }

        var transformed = Bitmap.createBitmap(
            originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true
        )

        if (cfg.resizePicture) {
            transformed = Bitmap.createScaledBitmap(transformed, 1280, 720, true)
        }

        val out = ByteArrayOutputStream()
        transformed.compress(Bitmap.CompressFormat.JPEG, 92, out)
        return out.toByteArray()
    }
}
