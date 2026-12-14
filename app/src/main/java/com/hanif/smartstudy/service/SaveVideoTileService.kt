package com.hanif.smartstudy.service

import android.annotation.TargetApi
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.hanif.smartstudy.MainActivity

/**
 * Quick Settings টাইল "ভিডিও সেভ" (2026-12-15)।
 * Facebook-এ Share → Copy link করার পর উপর থেকে প্যানেল নামিয়ে এই টাইলে
 * চাপলেই Smart Study খুলে কপি করা লিংকের সেভ ব্যানার/স্ক্রিন আসবে —
 * Facebook-এর লম্বা শেয়ার শিট ঘুরতে হবে না।
 */
@TargetApi(Build.VERSION_CODES.N)
class SaveVideoTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = "com.hanif.smartstudy.action.SAVE_FROM_CLIPBOARD"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
