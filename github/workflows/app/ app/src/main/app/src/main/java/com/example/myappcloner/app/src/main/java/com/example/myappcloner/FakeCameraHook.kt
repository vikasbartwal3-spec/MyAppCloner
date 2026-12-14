package com.example.myappcloner

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Camera
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import top.canyie.pine.Pine
import top.canyie.pine.callback.MethodHook

object FakeCameraHook {
    private var hooked = false

    fun init(context: Context) {
        if (hooked) return
        hooked = true

        try {
            val takePictureMethod = Camera::class.java.getDeclaredMethod(
                "takePicture",
                Camera.ShutterCallback::class.java,
                Camera.PictureCallback::class.java,
                Camera.PictureCallback::class.java,
                Camera.PictureCallback::class.java
            )

            Pine.hook(takePictureMethod, object : MethodHook() {
                override fun beforeCall(callFrame: Pine.CallFrame) {
                    val jpegBytes = FakeCameraConfig.buildProcessedJpegBytes(context) ?: return
                    val shutter = callFrame.args[0] as? Camera.ShutterCallback
                    val jpegCallback = callFrame.args[3] as? Camera.PictureCallback

                    if (jpegCallback != null) {
                        shutter?.onShutter()
                        jpegCallback.onPictureTaken(jpegBytes, callFrame.thisObject as Camera)
                        callFrame.result = null
                    }
                }
            })

            val startActivityForResult = Activity::class.java.getDeclaredMethod(
                "startActivityForResult",
                Intent::class.java,
                Int::class.javaPrimitiveType,
                Bundle::class.java
            )

            Pine.hook(startActivityForResult, object : MethodHook() {
                override fun beforeCall(callFrame: Pine.CallFrame) {
                    val intent = callFrame.args[0] as? Intent ?: return
                    if (intent.action != MediaStore.ACTION_IMAGE_CAPTURE) return

                    val jpegBytes = FakeCameraConfig.buildProcessedJpegBytes(context) ?: return
                    val outputUri = intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT)
                    val activity = callFrame.thisObject as Activity
                    val requestCode = callFrame.args[1] as Int

                    if (outputUri != null) {
                        activity.contentResolver.openOutputStream(outputUri)?.use { stream ->
                            stream.write(jpegBytes)
                        }
                        val onResult = Activity::class.java.getDeclaredMethod(
                            "onActivityResult",
                            Int::class.javaPrimitiveType,
                            Int::class.javaPrimitiveType,
                            Intent::class.java
                        )
                        onResult.isAccessible = true
                        onResult.invoke(activity, requestCode, Activity.RESULT_OK, Intent())
                        callFrame.result = null
                    }
                }
            })
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }
}
