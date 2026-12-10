package com.hanif.smartstudy.ui.sharevideo

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

/**
 * কভার ফ্রেম ধরা — ব্যবহারকারী নিজে pause করে, নিজের পড়ার জন্য,
 * স্ক্রিনে দেখা ফ্রেমটা কার্ডের কভার হিসেবে রাখেন (স্ক্রিনশটের মতোই)।
 * Android-এর অফিসিয়াল PixelCopy দিয়ে অ্যাপের নিজের Window থেকে
 * প্লেয়ারের অংশটুকু crop করে ছবি তোলা হয়। ছবি ফোনেই থাকে
 * (filesDir/study_covers), বাইরে ছড়ানো হয় না।
 * ফ্রেমটা প্রথমে temp ফাইলে ধরা হয় (tmp_<coverId>.jpg) — তারপর
 * CoverCropEditor-এ ব্যবহারকারী ঠিক করেন কোন অংশটা কভার হবে,
 * নিশ্চিত হলেই আসল কভার ফাইলে (<coverId>.jpg) সেভ হয়।
 */

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** প্লেয়ার ভিউয়ের অংশটুকু PixelCopy দিয়ে ধরে Bitmap ফেরত দেয়; ব্যর্থ হলে null। */
@SuppressLint("NewApi")
private suspend fun captureFrameBitmap(activity: Activity, view: View): Bitmap? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return null
    if (view.width <= 0 || view.height <= 0) return null
    val loc = IntArray(2)
    view.getLocationInWindow(loc)
    val rect = Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    val ok = suspendCancellableCoroutine<Boolean> { cont ->
        try {
            PixelCopy.request(
                activity.window, rect, bitmap,
                object : PixelCopy.OnPixelCopyFinishedListener {
                    override fun onPixelCopyFinished(result: Int) {
                        if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (e: Exception) {
            if (cont.isActive) cont.resume(false)
        }
    }
    if (!ok) { bitmap.recycle(); return null }
    return bitmap
}

/** প্লেয়ার ভিউয়ের ফ্রেম ধরে temp JPEG হিসেবে সেভ করে পথ ফেরত দেয়।
 *  ব্যর্থ হলে (কিছু ফোনে WebView ভিডিও surface ফাঁকা আসতে পারে) null।
 *  temp ফাইলটা ক্রপ এডিটরের কাজ শেষে (নিশ্চিত বা বাতিল — যেভাবেই হোক)
 *  মুছে যায়; আসল কভার ফাইলে সেভ হয় শুধু নিশ্চিত হলে। */
@SuppressLint("NewApi")
suspend fun captureCoverFrameTemp(activity: Activity, view: View, coverId: String): String? {
    val bitmap = captureFrameBitmap(activity, view) ?: return null
    // প্রায় পুরো কালো/ফাঁকা ফ্রেম হলে সেটা কভার হিসেবে রাখা অর্থহীন — বাতিল
    if (isMostlyBlank(bitmap)) { bitmap.recycle(); return null }
    return try {
        val dir = File(activity.filesDir, "study_covers").apply { mkdirs() }
        val file = File(dir, "tmp_$coverId.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        bitmap.recycle()
        file.absolutePath
    } catch (e: Exception) {
        bitmap.recycle(); null
    }
}

/** ফ্রেমটা প্রায় পুরো একরঙা (কালো/সাদা) কিনা — নমুনা পিক্সেল দেখে আন্দাজ। */
private fun isMostlyBlank(bitmap: Bitmap): Boolean {
    val stepX = maxOf(1, bitmap.width / 24)
    val stepY = maxOf(1, bitmap.height / 24)
    var total = 0
    var dark = 0
    var light = 0
    var y = stepY / 2
    while (y < bitmap.height) {
        var x = stepX / 2
        while (x < bitmap.width) {
            val p = bitmap.getPixel(x, y)
            val lum = (android.graphics.Color.red(p) * 299 +
                android.graphics.Color.green(p) * 587 +
                android.graphics.Color.blue(p) * 114) / 1000
            total++
            if (lum < 16) dark++
            if (lum > 240) light++
            x += stepX
        }
        y += stepY
    }
    if (total == 0) return true
    return dark > total * 0.97 || light > total * 0.97
}
