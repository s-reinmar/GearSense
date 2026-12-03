package com.gearsense.app.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SensorCategory(val order: Int) {
  Motion(0),
  Position(1),
  Environment(2),
}

data class SensorItemInfo(
  val id: String,
  val friendlyName: String,
  val rawName: String,
  val vendor: String,
  val powerFormatted: String,
  val category: SensorCategory,
  val unit: String,
  val isTriggerOnly: Boolean,
  val liveValueFormatted: String?,
  val supportsTriAxisChart: Boolean = false,
)

data class TriAxisSample(
  val x: Float,
  val y: Float,
  val z: Float,
)

data class SensorsState(
  val totalCount: Int,
  val groupedSensors: Map<SensorCategory, List<SensorItemInfo>>,
)

class SensorsRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  private data class SensorDescriptor(
    val id: String,
    val sensor: Sensor,
    val friendlyName: String,
    val vendor: String,
    val powerFormatted: String,
    val category: SensorCategory,
    val unit: String,
    val isTriggerOnly: Boolean,
    val shouldListen: Boolean,
    val supportsTriAxisChart: Boolean,
  )

  private class TriAxisSlot {
    private var latestX: Float = 0f
    private var latestY: Float = 0f
    private var latestZ: Float = 0f
    private var hasSample: Boolean = false

    @Synchronized
    fun update(x: Float, y: Float, z: Float) {
      latestX = x
      latestY = y
      latestZ = z
      hasSample = true
    }

    @Synchronized
    fun snapshot(): TriAxisSample? {
      if (!hasSample) return null
      return TriAxisSample(x = latestX, y = latestY, z = latestZ)
    }
  }

  fun readStaticSnapshot(): SensorsState {
    val descriptors = loadDescriptors()
    return buildState(descriptors, emptyMap())
  }

  fun observeSensors(uiUpdateIntervalMs: Long = 350L): Flow<SensorsState> = callbackFlow {
    val sensorManager = context.getSystemService(SensorManager::class.java)
    val descriptors = loadDescriptors()
    val latestValues = ConcurrentHashMap<String, FloatArray>()

    trySend(buildState(descriptors, latestValues))

    if (sensorManager == null || descriptors.isEmpty()) {
      awaitClose {}
      return@callbackFlow
    }

    val sensorToId = HashMap<Sensor, String>(descriptors.size)
    descriptors.forEach { descriptor ->
      sensorToId[descriptor.sensor] = descriptor.id
    }

    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent?) {
        val sensor = event?.sensor ?: return
        val values = event.values ?: return
        val id = sensorToId[sensor] ?: return
        latestValues[id] = values.copyOf()
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    descriptors
      .filter { it.shouldListen }
      .forEach { descriptor ->
        runCatching {
          sensorManager.registerListener(
            listener,
            descriptor.sensor,
            SensorManager.SENSOR_DELAY_UI,
          )
        }
      }

    val emitterJob = launch {
      while (isActive) {
        delay(uiUpdateIntervalMs)
        trySend(buildState(descriptors, latestValues))
      }
    }

    awaitClose {
      emitterJob.cancel()
      runCatching { sensorManager.unregisterListener(listener) }
    }
  }.flowOn(Dispatchers.Default)

  /**
   * Streams throttled X/Y/Z readings for a single 3-axis sensor (default ~18 FPS)
   * and unregisters the [SensorEventListener] immediately when collection stops.
   */
  fun observeTriAxisSensor(
    sensorId: String,
    throttleIntervalMs: Long = 55L,
  ): Flow<TriAxisSample> = callbackFlow {
    val sensorManager = context.getSystemService(SensorManager::class.java)
    val descriptor = loadDescriptors().firstOrNull { it.id == sensorId }
    if (sensorManager == null || descriptor == null || !descriptor.supportsTriAxisChart) {
      awaitClose {}
      return@callbackFlow
    }

    val slot = TriAxisSlot()
    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        if (values.size >= 3) {
          slot.update(values[0], values[1], values[2])
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    runCatching {
      sensorManager.registerListener(
        listener,
        descriptor.sensor,
        SensorManager.SENSOR_DELAY_GAME,
      )
    }

    val emitterJob = launch {
      while (isActive) {
        delay(throttleIntervalMs)
        slot.snapshot()?.let { sample ->
          trySend(sample)
        }
      }
    }

    awaitClose {
      emitterJob.cancel()
      runCatching { sensorManager.unregisterListener(listener) }
    }
  }.flowOn(Dispatchers.Default)

  private fun loadDescriptors(): List<SensorDescriptor> {
    val sensorManager = context.getSystemService(SensorManager::class.java) ?: return emptyList()
    val rawSensors = runCatching { sensorManager.getSensorList(Sensor.TYPE_ALL) }
      .getOrDefault(emptyList())

    return rawSensors.mapIndexed { index, sensor ->
      val (category, friendlyName, unit) = classifySensor(sensor)
      val reportingMode = sensor.reportingMode
      val isTrigger = reportingMode == Sensor.REPORTING_MODE_ONE_SHOT
      val isRestrictedBodySensor = sensor.type == Sensor.TYPE_HEART_RATE ||
        sensor.type == Sensor.TYPE_HEART_BEAT ||
        sensor.type == Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT

      SensorDescriptor(
        id = "${sensor.type}_${index}_${sensor.name}",
        sensor = sensor,
        friendlyName = friendlyName,
        vendor = sensor.vendor.orEmpty().trim().ifBlank { "Nieznany" },
        powerFormatted = String.format(polishLocale, "%.2f mA", sensor.power.coerceAtLeast(0f)),
        category = category,
        unit = unit,
        isTriggerOnly = isTrigger,
        shouldListen = !isTrigger && !isRestrictedBodySensor,
        supportsTriAxisChart = !isTrigger && isTriAxisChartSensor(sensor.type),
      )
    }
  }

  private fun isTriAxisChartSensor(sensorType: Int): Boolean = when (sensorType) {
    Sensor.TYPE_ACCELEROMETER,
    Sensor.TYPE_ACCELEROMETER_UNCALIBRATED,
    Sensor.TYPE_GYROSCOPE,
    Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
    Sensor.TYPE_MAGNETIC_FIELD,
    Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED,
    Sensor.TYPE_GRAVITY,
    Sensor.TYPE_LINEAR_ACCELERATION -> true
    else -> false
  }

  private fun buildState(
    descriptors: List<SensorDescriptor>,
    latestValues: Map<String, FloatArray>,
  ): SensorsState {
    val items = descriptors.map { descriptor ->
      val rawValues = latestValues[descriptor.id]
      val formatted = rawValues?.let { values ->
        formatSensorValues(
          sensorType = descriptor.sensor.type,
          values = values,
          unit = descriptor.unit,
        )
      }

      SensorItemInfo(
        id = descriptor.id,
        friendlyName = descriptor.friendlyName,
        rawName = descriptor.sensor.name.orEmpty().trim(),
        vendor = descriptor.vendor,
        powerFormatted = descriptor.powerFormatted,
        category = descriptor.category,
        unit = descriptor.unit,
        isTriggerOnly = descriptor.isTriggerOnly,
        liveValueFormatted = formatted,
        supportsTriAxisChart = descriptor.supportsTriAxisChart,
      )
    }

    val grouped = linkedMapOf<SensorCategory, List<SensorItemInfo>>()
    SensorCategory.entries
      .sortedBy { it.order }
      .forEach { category ->
        val categoryItems = items.filter { it.category == category }
        if (categoryItems.isNotEmpty()) {
          grouped[category] = categoryItems
        }
      }

    return SensorsState(
      totalCount = items.size,
      groupedSensors = grouped,
    )
  }

  private fun classifySensor(sensor: Sensor): Triple<SensorCategory, String, String> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sensor.type == Sensor.TYPE_HINGE_ANGLE) {
      return Triple(SensorCategory.Motion, "Kąt zawiasu", "°")
    }

    @Suppress("DEPRECATION")
    return when (sensor.type) {
      // Motion (Ruch)
      Sensor.TYPE_ACCELEROMETER -> Triple(SensorCategory.Motion, "Akcelerometr", "m/s²")
      Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> Triple(SensorCategory.Motion, "Akcelerometr (nieskalibrowany)", "m/s²")
      Sensor.TYPE_GRAVITY -> Triple(SensorCategory.Motion, "Czujnik grawitacji", "m/s²")
      Sensor.TYPE_LINEAR_ACCELERATION -> Triple(SensorCategory.Motion, "Przyspieszenie liniowe", "m/s²")
      Sensor.TYPE_GYROSCOPE -> Triple(SensorCategory.Motion, "Żyroskop", "rad/s")
      Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> Triple(SensorCategory.Motion, "Żyroskop (nieskalibrowany)", "rad/s")
      Sensor.TYPE_ROTATION_VECTOR -> Triple(SensorCategory.Motion, "Wektor obrotu", "")
      Sensor.TYPE_STEP_COUNTER -> Triple(SensorCategory.Motion, "Licznik kroków", "kroków")
      Sensor.TYPE_STEP_DETECTOR -> Triple(SensorCategory.Motion, "Detektor kroków", "")
      Sensor.TYPE_SIGNIFICANT_MOTION -> Triple(SensorCategory.Motion, "Wykrywanie znacznego ruchu", "")
      Sensor.TYPE_MOTION_DETECT -> Triple(SensorCategory.Motion, "Detektor ruchu", "")
      Sensor.TYPE_STATIONARY_DETECT -> Triple(SensorCategory.Motion, "Detektor bezruchu", "")

      // Position (Pozycja)
      Sensor.TYPE_MAGNETIC_FIELD -> Triple(SensorCategory.Position, "Magnetometr (kompas)", "µT")
      Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> Triple(SensorCategory.Position, "Magnetometr (nieskalibrowany)", "µT")
      Sensor.TYPE_GAME_ROTATION_VECTOR -> Triple(SensorCategory.Position, "Wektor obrotu (gry)", "")
      Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> Triple(SensorCategory.Position, "Wektor obrotu geomagnetyczny", "")
      Sensor.TYPE_PROXIMITY -> Triple(SensorCategory.Position, "Czujnik zbliżeniowy", "cm")
      Sensor.TYPE_POSE_6DOF -> Triple(SensorCategory.Position, "Pozycja 6DoF", "")
      Sensor.TYPE_ORIENTATION -> Triple(SensorCategory.Position, "Orientacja", "°")

      // Environment (Środowisko)
      Sensor.TYPE_LIGHT -> Triple(SensorCategory.Environment, "Czujnik światła", "lx")
      Sensor.TYPE_PRESSURE -> Triple(SensorCategory.Environment, "Barometr (ciśnienie)", "hPa")
      Sensor.TYPE_AMBIENT_TEMPERATURE -> Triple(SensorCategory.Environment, "Termometr otoczenia", "°C")
      Sensor.TYPE_RELATIVE_HUMIDITY -> Triple(SensorCategory.Environment, "Higrometr (wilgotność)", "%")
      Sensor.TYPE_TEMPERATURE -> Triple(SensorCategory.Environment, "Czujnik temperatury", "°C")

      else -> classifyUnknownSensor(sensor)
    }
  }

  private fun classifyUnknownSensor(sensor: Sensor): Triple<SensorCategory, String, String> {
    val rawName = sensor.name.orEmpty().trim().ifBlank { "Czujnik #${sensor.type}" }
    val lower = rawName.lowercase(Locale.ROOT)
    val category = when {
      lower.containsAny("light", "lux", "press", "baro", "temp", "humid", "ambient") ->
        SensorCategory.Environment
      lower.containsAny("mag", "compass", "prox", "orient", "geomag", "pose", "tilt", "heading") ->
        SensorCategory.Position
      else -> SensorCategory.Motion
    }
    return Triple(category, rawName, "")
  }

  private fun formatSensorValues(
    sensorType: Int,
    values: FloatArray,
    unit: String,
  ): String {
    if (values.isEmpty()) return ""
    val suffix = if (unit.isNotEmpty()) " $unit" else ""

    val isSingleAxis = sensorType == Sensor.TYPE_LIGHT ||
      sensorType == Sensor.TYPE_PRESSURE ||
      sensorType == Sensor.TYPE_PROXIMITY ||
      sensorType == Sensor.TYPE_AMBIENT_TEMPERATURE ||
      sensorType == Sensor.TYPE_RELATIVE_HUMIDITY ||
      sensorType == Sensor.TYPE_STEP_COUNTER ||
      (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sensorType == Sensor.TYPE_HINGE_ANGLE)

    return when {
      sensorType == Sensor.TYPE_STEP_COUNTER -> {
        "${values[0].toLong()}$suffix"
      }
      isSingleAxis || values.size == 1 -> {
        "${String.format(polishLocale, "%.1f", values[0])}$suffix"
      }
      values.size >= 3 -> {
        val x = String.format(polishLocale, "%.2f", values[0])
        val y = String.format(polishLocale, "%.2f", values[1])
        val z = String.format(polishLocale, "%.2f", values[2])
        "X: $x · Y: $y · Z: $z$suffix"
      }
      else -> {
        val formatted = values.joinToString(" · ") { String.format(polishLocale, "%.2f", it) }
        "$formatted$suffix"
      }
    }
  }

  private fun String.containsAny(vararg keywords: String): Boolean {
    return keywords.any { keyword -> this.contains(keyword) }
  }
}
