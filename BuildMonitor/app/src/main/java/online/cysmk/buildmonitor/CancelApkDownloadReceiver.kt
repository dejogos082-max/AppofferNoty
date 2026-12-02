package online.cysmk.buildmonitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager

class CancelApkDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("work_name") ?: return
        WorkManager.getInstance(context).cancelUniqueWork(name)
    }
}