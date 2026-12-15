package com.petalo.ciclo.wear.body

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.UserActivityInfo
import androidx.health.services.client.data.UserActivityState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Lo que el reloj juntó hoy. Los valores en null son los que este modelo no mide o aún no llegan. */
data class BodyData(
    val steps: Long? = null,
    val calories: Double? = null,
    val distanceMeters: Double? = null,
    val floors: Double? = null,
    val lastHeartRate: Int? = null,
    val lastHeartRateAt: Instant? = null,
    val minHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val sleepMinutes: Int? = null,
) {
    val isEmpty: Boolean
        get() = listOf(steps, calories, distanceMeters, floors, lastHeartRate, sleepMinutes).all { it == null }
}

/**
 * Patrón Repository para los datos del cuerpo: se guardan solo en el reloj
 * (preferencias privadas de la app, sin internet ni respaldo en la nube).
 * Los totales del día se borran solos cuando cambia la fecha.
 */
class BodyStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val zone get() = ZoneId.systemDefault()
    private fun today() = LocalDate.now(zone).toString()

    var passiveOn: Boolean
        get() = prefs.getBoolean(KEY_PASSIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_PASSIVE, value).apply()

    fun read(): BodyData {
        val isToday = prefs.getString(KEY_DATE, null) == today()
        fun long(key: String) = if (isToday && prefs.contains(key)) prefs.getLong(key, 0) else null
        fun double(key: String) = if (isToday && prefs.contains(key)) prefs.getFloat(key, 0f).toDouble() else null
        fun int(key: String) = if (isToday && prefs.contains(key)) prefs.getInt(key, 0) else null
        val hrAt = if (prefs.contains(KEY_HR_AT)) Instant.ofEpochMilli(prefs.getLong(KEY_HR_AT, 0)) else null
        // El último pulso se muestra si es de las últimas 6 horas.
        val hrFresh = hrAt != null && Duration.between(hrAt, Instant.now()) < Duration.ofHours(6)
        val sleepFresh = prefs.getString(KEY_SLEEP_DATE, null) == today()
        return BodyData(
            steps = long(KEY_STEPS),
            calories = double(KEY_CALORIES),
            distanceMeters = double(KEY_DISTANCE),
            floors = double(KEY_FLOORS),
            lastHeartRate = if (hrFresh) prefs.getInt(KEY_HR, 0) else null,
            lastHeartRateAt = if (hrFresh) hrAt else null,
            minHeartRate = int(KEY_HR_MIN),
            maxHeartRate = int(KEY_HR_MAX),
            sleepMinutes = if (sleepFresh) prefs.getInt(KEY_SLEEP_MIN, 0) else null,
        )
    }

    /** Se actualiza en vivo cuando el servicio en segundo plano guarda algo nuevo. */
    fun observe(): Flow<BodyData> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(read())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Guarda lo que manda Health Services (en lotes, a veces con retraso). */
    fun record(points: DataPointContainer) {
        val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        val edit = prefs.edit()
        startDayIfNeeded(edit)

        points.getData(DataType.STEPS_DAILY).maxByOrNull { it.getEndInstant(boot) }?.let { edit.putLong(KEY_STEPS, it.value) }
        points.getData(DataType.CALORIES_DAILY).maxByOrNull { it.getEndInstant(boot) }?.let { edit.putFloat(KEY_CALORIES, it.value.toFloat()) }
        points.getData(DataType.DISTANCE_DAILY).maxByOrNull { it.getEndInstant(boot) }?.let { edit.putFloat(KEY_DISTANCE, it.value.toFloat()) }
        points.getData(DataType.FLOORS_DAILY).maxByOrNull { it.getEndInstant(boot) }?.let { edit.putFloat(KEY_FLOORS, it.value.toFloat()) }

        points.getData(DataType.HEART_RATE_BPM)
            .filter { it.value > 0 }
            .forEach { heartRate(edit, it.value.toInt(), it.getTimeInstant(boot)) }
        edit.apply()
    }

    /** Un pulso medido en vivo desde la pantalla «Mi cuerpo». */
    fun recordLive(bpm: Int) {
        if (bpm <= 0) return
        val edit = prefs.edit()
        startDayIfNeeded(edit)
        heartRate(edit, bpm, Instant.now())
        edit.apply()
    }

    /** El reloj avisa cuando ella se duerme y cuando despierta: así sabemos cuánto durmió. */
    fun activity(info: UserActivityInfo) {
        val edit = prefs.edit()
        val change = info.stateChangeTime
        if (info.userActivityState == UserActivityState.USER_ACTIVITY_ASLEEP) {
            if (!prefs.contains(KEY_SLEEP_START)) edit.putLong(KEY_SLEEP_START, change.toEpochMilli())
        } else if (prefs.contains(KEY_SLEEP_START)) {
            val start = Instant.ofEpochMilli(prefs.getLong(KEY_SLEEP_START, 0))
            val minutes = Duration.between(start, change).toMinutes()
            if (minutes in 60..(16 * 60)) {
                edit.putInt(KEY_SLEEP_MIN, minutes.toInt())
                edit.putString(KEY_SLEEP_DATE, change.atZone(zone).toLocalDate().toString())
            }
            edit.remove(KEY_SLEEP_START)
        }
        edit.apply()
    }

    private fun heartRate(edit: SharedPreferences.Editor, bpm: Int, at: Instant) {
        val lastAt = prefs.getLong(KEY_HR_AT, 0)
        if (at.toEpochMilli() >= lastAt) {
            edit.putInt(KEY_HR, bpm)
            edit.putLong(KEY_HR_AT, at.toEpochMilli())
        }
        if (at.atZone(zone).toLocalDate().toString() == today()) {
            val min = if (prefs.contains(KEY_HR_MIN)) prefs.getInt(KEY_HR_MIN, bpm) else bpm
            val max = if (prefs.contains(KEY_HR_MAX)) prefs.getInt(KEY_HR_MAX, bpm) else bpm
            edit.putInt(KEY_HR_MIN, minOf(min, bpm))
            edit.putInt(KEY_HR_MAX, maxOf(max, bpm))
        }
    }

    /** Si cambió el día, borra los totales de ayer. */
    private fun startDayIfNeeded(edit: SharedPreferences.Editor) {
        if (prefs.getString(KEY_DATE, null) == today()) return
        listOf(KEY_STEPS, KEY_CALORIES, KEY_DISTANCE, KEY_FLOORS, KEY_HR_MIN, KEY_HR_MAX).forEach(edit::remove)
        edit.putString(KEY_DATE, today())
        edit.commit()
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val FILE = "petalo_cuerpo"
        const val KEY_PASSIVE = "pasivo"
        const val KEY_DATE = "fecha"
        const val KEY_STEPS = "pasos"
        const val KEY_CALORIES = "calorias"
        const val KEY_DISTANCE = "distancia"
        const val KEY_FLOORS = "pisos"
        const val KEY_HR = "pulso"
        const val KEY_HR_AT = "pulso_hora"
        const val KEY_HR_MIN = "pulso_min"
        const val KEY_HR_MAX = "pulso_max"
        const val KEY_SLEEP_START = "sueno_inicio"
        const val KEY_SLEEP_MIN = "sueno_minutos"
        const val KEY_SLEEP_DATE = "sueno_fecha"
    }
}
