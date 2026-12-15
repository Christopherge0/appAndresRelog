package com.petalo.ciclo.wear.body

import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.UserActivityInfo

/** Health Services despierta este servicio con lo que midió el reloj en segundo plano. */
class PassiveBodyService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        BodyStore(this).record(dataPoints)
    }

    override fun onUserActivityInfoReceived(info: UserActivityInfo) {
        BodyStore(this).activity(info)
    }
}
