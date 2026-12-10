package com.nexusvr.app.vr.environment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

private const val TAG = "NexusVR-Environment"

/**
 * Resolves environment IDs (including "custom:<uri>") to an [Environment], and
 * decodes imported 360° photos off the GL thread. The decoded Bitmap is handed
 * to SkyboxRenderer.setPanoramaBitmap() via GLSurfaceView.queueEvent by the
 * caller (VRActivity), since GL texture upload must happen on the GL thread.
 */
class EnvironmentRepository(private val context: Context) {

    fun resolve(environmentId: String): Environment {
        if (environmentId.startsWith("custom:")) {
            return EnvironmentCatalog.customPanorama(environmentId.removePrefix("custom:"))
        }
        return EnvironmentCatalog.byId(environmentId)
    }

    /**
     * Decodes the picked image, downscaling if it's larger than a safe GL
     * texture size on mid-range GPUs. Call off the main thread.
     */
    fun decodePanorama(uri: Uri, maxDimension: Int = 4096): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(input, null, bounds)

                var sampleSize = 1
                while ((bounds.outWidth / sampleSize) > maxDimension || (bounds.outHeight / sampleSize) > maxDimension) {
                    sampleSize *= 2
                }

                context.contentResolver.openInputStream(uri)?.use { secondInput ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    BitmapFactory.decodeStream(secondInput, null, opts)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode panorama from $uri", e)
            null
        }
    }
}
