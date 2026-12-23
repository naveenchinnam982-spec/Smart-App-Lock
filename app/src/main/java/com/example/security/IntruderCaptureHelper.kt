package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File

object IntruderCaptureHelper {

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun captureIntruderPhoto(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        onPhotoCaptured: (File) -> Unit,
        onError: (Exception) -> Unit = {}
    ) {
        if (!hasCameraPermission(context)) {
            onError(SecurityException("Camera permission not granted"))
            return
        }
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            onError(IllegalStateException("Lifecycle is not active for camera capture"))
            return
        }

        val appContext = context.applicationContext
        try {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(appContext)
            cameraProviderFuture.addListener({
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    return@addListener
                }
                var cameraProvider: ProcessCameraProvider? = null
                try {
                    cameraProvider = cameraProviderFuture.get()
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    val cameraSelector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        imageCapture
                    )

                    val intruderDir = File(appContext.filesDir, "intruders").apply {
                        if (!exists()) mkdirs()
                    }
                    val photoFile = File(intruderDir, "intruder_${System.currentTimeMillis()}.jpg")
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

                    imageCapture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(appContext),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                try {
                                    cameraProvider?.unbindAll()
                                } catch (_: Exception) {}
                                onPhotoCaptured(photoFile)
                            }

                            override fun onError(exc: ImageCaptureException) {
                                try {
                                    cameraProvider?.unbindAll()
                                } catch (_: Exception) {}
                                onError(exc)
                            }
                        }
                    )
                } catch (e: Exception) {
                    try {
                        cameraProvider?.unbindAll()
                    } catch (_: Exception) {}
                    onError(e)
                }
            }, ContextCompat.getMainExecutor(appContext))
        } catch (e: Exception) {
            onError(e)
        }
    }
}
