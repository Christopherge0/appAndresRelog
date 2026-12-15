package com.petalo.ciclo.wear.body

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/** Al reiniciar el reloj el registro se pierde: lo volvemos a pedir. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!BodyStore(context).passiveOn) return
        // Health Services puede tardar más de 10 s al encender: lo hace WorkManager.
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<RegisterBodyWorker>().build())
    }
}

class RegisterBodyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        SensorsManager(applicationContext).startPassive()
        return Result.success()
    }
}
