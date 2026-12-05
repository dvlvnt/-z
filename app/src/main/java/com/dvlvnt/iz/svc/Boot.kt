package com.dvlvnt.iz.svc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dvlvnt.iz.data.Store

/** Telefon yeniden başlayınca kaldığı yerden devam eder. */
class Boot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        when (Store.role) {
            "admin" -> if (Store.code != null) WatchService.start(c)
            "share" -> if (Store.paired) ShareService.start(c)
        }
    }
}
