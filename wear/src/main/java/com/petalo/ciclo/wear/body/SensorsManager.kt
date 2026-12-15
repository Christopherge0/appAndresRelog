package com.petalo.ciclo.wear.body

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.data.PassiveListenerConfig
import androidx.health.services.client.data.UserActivityState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Qué sensores tiene este reloj. Lo que no tenga, la pantalla no lo muestra. */
data class BodyCapabilities(
    val liveHeartRate: Boolean,
    val passiveTypes: Set<DataType<*, *>>,
    val sleepState: Boolean,
) {
    val steps get() = DataType.STEPS_DAILY in passiveTypes
    val calories get() = DataType.CALORIES_DAILY in passiveTypes
    val distance get() = DataType.DISTANCE_DAILY in passiveTypes
    val floors get() = DataType.FLOORS_DAILY in passiveTypes
    val passiveHeartRate get() = DataType.HEART_RATE_BPM in passiveTypes
    val anything get() = liveHeartRate || passiveTypes.isNotEmpty() || sleepState

    companion object {
        val NONE = BodyCapabilities(false, emptySet(), false)
    }
}

/** Una lectura del pulso en vivo. [bpm] es null mientras el sensor se acomoda. */
data class LiveHeart(val bpm: Int?, val onWrist: Boolean)

/** Permisos que pide cada versión de Wear OS (el Galaxy Watch 8 ya usa los nuevos de Wear OS 6). */
object BodyPermissions {
    private const val HEART_NEW = "android.permission.health.READ_HEART_RATE"
    private const val BACKGROUND_OLD = "android.permission.BODY_SENSORS_BACKGROUND"
    private const val BACKGROUND_NEW = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

    /** Pulso y actividad: se piden juntos la primera vez. */
    val foreground: Array<String>
        get() = buildList {
            add(Manifest.permission.BODY_SENSORS)
            if (Build.VERSION.SDK_INT >= 36) add(HEART_NEW)
            add(Manifest.permission.ACTIVITY_RECOGNITION)
        }.toTypedArray()

    /** Pulso todo el día (en segundo plano): Android lo pide aparte y después. */
    val background: String?
        get() = when {
            Build.VERSION.SDK_INT >= 36 -> BACKGROUND_NEW
            Build.VERSION.SDK_INT >= 33 -> BACKGROUND_OLD
            else -> null
        }

    private fun has(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun heart(context: Context) = has(context, Manifest.permission.BODY_SENSORS) ||
        (Build.VERSION.SDK_INT >= 36 && has(context, HEART_NEW))

    fun activity(context: Context) = has(context, Manifest.permission.ACTIVITY_RECOGNITION)

    fun backgroundHeart(context: Context) = background?.let { has(context, it) } ?: true

    fun needsBackground(context: Context) = heart(context) && !backgroundHeart(context)
}

/**
 * Gestor de sensores: una sola puerta a Health Services de Wear OS.
 * Detecta qué mide este reloj, mide el pulso en vivo y deja un servicio
 * juntando pasos, calorías, distancia, pisos, pulso y sueño en segundo plano.
 * Nada sale del reloj.
 */
class SensorsManager(context: Context) {
    private val appContext = context.applicationContext
    private val client = HealthServices.getClient(appContext)
    private val store = BodyStore(appContext)

    suspend fun capabilities(): BodyCapabilities = runCatching {
        val measure = client.measureClient.getCapabilitiesAsync().await()
        val passive = client.passiveMonitoringClient.getCapabilitiesAsync().await()
        val wanted = setOf<DataType<*, *>>(
            DataType.STEPS_DAILY,
            DataType.CALORIES_DAILY,
            DataType.DISTANCE_DAILY,
            DataType.FLOORS_DAILY,
            DataType.HEART_RATE_BPM,
        )
        BodyCapabilities(
            liveHeartRate = DataType.HEART_RATE_BPM in measure.supportedDataTypesMeasure,
            passiveTypes = passive.supportedDataTypesPassiveMonitoring.filter { it in wanted }.toSet(),
            sleepState = UserActivityState.USER_ACTIVITY_ASLEEP in passive.supportedUserActivityStates,
        )
    }.getOrDefault(BodyCapabilities.NONE)

    /**
     * Registra (o vuelve a registrar) la recolección en segundo plano con lo que
     * este reloj tiene y los permisos que ella dio. Devuelve true si quedó activa.
     */
    suspend fun startPassive(): Boolean {
        val caps = capabilities()
        val activity = BodyPermissions.activity(appContext)
        val heart = BodyPermissions.heart(appContext) && BodyPermissions.backgroundHeart(appContext)
        val types = caps.passiveTypes.filter { type ->
            if (type == DataType.HEART_RATE_BPM) heart else activity
        }.toSet()
        val sleep = activity && caps.sleepState
        if (types.isEmpty() && !sleep) return false
        val config = PassiveListenerConfig.builder()
            .setDataTypes(types)
            .setShouldUserActivityInfoBeRequested(sleep)
            .build()
        return runCatching {
            client.passiveMonitoringClient
                .setPassiveListenerServiceAsync(PassiveBodyService::class.java, config)
                .await()
            store.passiveOn = true
            true
        }.getOrDefault(false)
    }

    suspend fun stopPassive() {
        runCatching { client.passiveMonitoringClient.clearPassiveListenerServiceAsync().await() }
        store.passiveOn = false
    }

    /** Pulso en vivo mientras la pantalla está abierta. Al salir se apaga el sensor. */
    fun liveHeartRate(): Flow<LiveHeart> = callbackFlow {
        val callback = object : MeasureCallback {
            override fun onAvailabilityChanged(dataType: DeltaDataType<*, *>, availability: Availability) {
                if (availability is DataTypeAvailability) {
                    trySend(LiveHeart(null, availability == DataTypeAvailability.AVAILABLE))
                }
            }

            override fun onDataReceived(data: DataPointContainer) {
                val bpm = data.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt() ?: return
                if (bpm > 0) {
                    store.recordLive(bpm)
                    trySend(LiveHeart(bpm, true))
                }
            }
        }
        client.measureClient.registerMeasureCallback(DataType.HEART_RATE_BPM, callback)
        awaitClose {
            client.measureClient.unregisterMeasureCallbackAsync(DataType.HEART_RATE_BPM, callback)
        }
    }
}
