package com.gearsense.app.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.LongAdder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

enum class StressTestDuration(
  val minutes: Int,
  val totalSeconds: Int,
) {
  OneMinute(minutes = 1, totalSeconds = 60),
  ThreeMinutes(minutes = 3, totalSeconds = 180),
  FiveMinutes(minutes = 5, totalSeconds = 300),
}

enum class StressTestPhase {
  Idle,
  Running,
  Completed,
  StoppedByUser,
  StoppedBySafety,
  StoppedByBackground,
}

sealed interface SafetyKillReason {
  data class BatteryOverheat(
    val temperatureCelsius: Float,
    val thresholdCelsius: Float,
  ) : SafetyKillReason

  data class SystemThermalThrottle(
    val thermalLevel: SystemThermalLevel,
  ) : SafetyKillReason
}

data class StressTestSample(
  val elapsedSeconds: Int,
  val kOpsPerSecond: Float,
  val batteryTempCelsius: Float?,
  val currentMilliAmps: Int?,
  val thermalLevel: SystemThermalLevel,
)

data class StressTestSummary(
  val stabilityPercent: Float,
  val usedLastWindowForStability: Boolean,
  val peakKOpsPerSecond: Float,
  val averageKOpsPerSecond: Float,
  val minKOpsPerSecond: Float,
  val maxBatteryTempCelsius: Float?,
  val peakCurrentDrawMa: Int?,
  val elapsedSeconds: Int,
  val plannedSeconds: Int,
  val workerThreadCount: Int,
  val endReason: StressTestPhase,
  val safetyReason: SafetyKillReason?,
)

data class StressTestState(
  val phase: StressTestPhase = StressTestPhase.Idle,
  val selectedDuration: StressTestDuration = StressTestDuration.ThreeMinutes,
  val workerThreadCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
  val elapsedSeconds: Int = 0,
  val remainingSeconds: Int = StressTestDuration.ThreeMinutes.totalSeconds,
  val currentKOpsPerSecond: Float = 0f,
  val peakKOpsPerSecond: Float = 0f,
  val currentPerformancePercent: Float = 0f,
  val currentBatteryTempCelsius: Float? = null,
  val currentCurrentMa: Int? = null,
  val currentThermalLevel: SystemThermalLevel = SystemThermalLevel.Optimal,
  val samples: List<StressTestSample> = emptyList(),
  val safetyReason: SafetyKillReason? = null,
  val summary: StressTestSummary? = null,
)

private data class TelemetrySnapshot(
  val batteryTempCelsius: Float?,
  val currentMilliAmps: Int?,
  val thermalLevel: SystemThermalLevel,
)

/**
 * Safe multi-core CPU & thermal stress-test engine running deterministic SHA-256 loops
 * across [Runtime.availableProcessors] coroutines on [Dispatchers.Default].
 *
 * Enforces an automatic thermal kill-switch when battery temperature exceeds [SAFETY_MAX_BATTERY_TEMP_C]
 * or Android [PowerManager] reports SEVERE / CRITICAL (or higher) thermal status.
 */
class StressTestEngine(
  context: Context,
) {
  private val appContext: Context = context.applicationContext
  private val workerCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
  private val operationCounter = LongAdder()

  private val _state = MutableStateFlow(
    StressTestState(
      workerThreadCount = workerCount,
    ),
  )
  val state: StateFlow<StressTestState> = _state.asStateFlow()

  private var runJob: Job? = null

  suspend fun refreshIdleTelemetry() {
    if (_state.value.phase == StressTestPhase.Running) return
    val snapshot = withContext(Dispatchers.IO) { readTelemetrySnapshot() }
    _state.update { current ->
      if (current.phase == StressTestPhase.Running) {
        current
      } else {
        current.copy(
          currentBatteryTempCelsius = snapshot.batteryTempCelsius,
          currentCurrentMa = snapshot.currentMilliAmps,
          currentThermalLevel = snapshot.thermalLevel,
        )
      }
    }
  }

  fun selectDuration(duration: StressTestDuration) {
    if (_state.value.phase == StressTestPhase.Running) return
    _state.update { current ->
      current.copy(
        selectedDuration = duration,
        elapsedSeconds = 0,
        remainingSeconds = duration.totalSeconds,
      )
    }
  }

  fun start(scope: CoroutineScope) {
    if (_state.value.phase == StressTestPhase.Running) return
    runJob?.cancel()
    operationCounter.reset()

    val duration = _state.value.selectedDuration

    // Run countdown timer & telemetry orchestrator on Dispatchers.IO so Dispatchers.Default CPU workers can never starve it
    runJob = scope.launch(Dispatchers.IO) {
      val initialTelemetry = readTelemetrySnapshot()
      val preflightSafety = evaluateSafetyKillSwitch(initialTelemetry)
      if (preflightSafety != null) {
        _state.update { current ->
          current.copy(
            phase = StressTestPhase.StoppedBySafety,
            elapsedSeconds = 0,
            remainingSeconds = duration.totalSeconds,
            currentKOpsPerSecond = 0f,
            peakKOpsPerSecond = 0f,
            currentPerformancePercent = 0f,
            currentBatteryTempCelsius = initialTelemetry.batteryTempCelsius,
            currentCurrentMa = initialTelemetry.currentMilliAmps,
            currentThermalLevel = initialTelemetry.thermalLevel,
            samples = emptyList(),
            safetyReason = preflightSafety,
            summary = null,
          )
        }
        return@launch
      }

      _state.value = StressTestState(
        phase = StressTestPhase.Running,
        selectedDuration = duration,
        workerThreadCount = workerCount,
        elapsedSeconds = 0,
        remainingSeconds = duration.totalSeconds,
        currentBatteryTempCelsius = initialTelemetry.batteryTempCelsius,
        currentCurrentMa = initialTelemetry.currentMilliAmps,
        currentThermalLevel = initialTelemetry.thermalLevel,
      )

      val powerManager = appContext.getSystemService(PowerManager::class.java)
      val asyncThermalViolation = AtomicReference<SafetyKillReason?>(null)
      var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
        val listener = PowerManager.OnThermalStatusChangedListener { rawStatus ->
          val level = mapThermalLevel(rawStatus)
          if (isCriticalThermalLevel(level)) {
            asyncThermalViolation.compareAndSet(
              null,
              SafetyKillReason.SystemThermalThrottle(level),
            )
          }
        }
        runCatching { powerManager.addThermalStatusListener(listener) }
        thermalListener = listener
      }

      try {
        coroutineScope {
          val workerJobs = List(workerCount) { workerIndex ->
            launch(Dispatchers.Default) {
              runDeterministicWorkerLoop(workerIndex)
            }
          }

          val collectedSamples = mutableListOf<StressTestSample>()
          var peakKOps = 0f
          val testStartRealtimeMs = SystemClock.elapsedRealtime()
          var lastTickRealtimeMs = testStartRealtimeMs
          var finalPhase = StressTestPhase.Completed
          var finalSafetyReason: SafetyKillReason? = null

          for (second in 1..duration.totalSeconds) {
            val targetTickRealtimeMs = testStartRealtimeMs + second * SAMPLE_INTERVAL_MS
            // Wake every 200ms until the next 1-second boundary so thermal listener violations stop workers rapidly
            while (isActive) {
              val remainingStepMs = targetTickRealtimeMs - SystemClock.elapsedRealtime()
              if (remainingStepMs <= 0L) break
              delay(minOf(SAFETY_POLL_STEP_MS, remainingStepMs))
              val immediateViolation = asyncThermalViolation.get()
              if (immediateViolation != null) {
                finalPhase = StressTestPhase.StoppedBySafety
                finalSafetyReason = immediateViolation
                break
              }
            }

            if (finalSafetyReason != null) {
              workerJobs.forEach { it.cancel() }
              break
            }

            ensureActive()

            val nowRealtimeMs = SystemClock.elapsedRealtime()
            val actualWindowSeconds = ((nowRealtimeMs - lastTickRealtimeMs).coerceAtLeast(250L)) / 1000.0
            lastTickRealtimeMs = nowRealtimeMs

            val opsInWindow = operationCounter.sumThenReset()
            val kOpsPerSec = ((opsInWindow / actualWindowSeconds) / 1_000.0).toFloat().coerceAtLeast(0f)
            if (kOpsPerSec > peakKOps) {
              peakKOps = kOpsPerSec
            }

            val telemetry = readTelemetrySnapshot()
            val sample = StressTestSample(
              elapsedSeconds = second,
              kOpsPerSecond = kOpsPerSec,
              batteryTempCelsius = telemetry.batteryTempCelsius,
              currentMilliAmps = telemetry.currentMilliAmps,
              thermalLevel = telemetry.thermalLevel,
            )
            collectedSamples += sample

            val perfPercent = if (peakKOps > 0f) {
              ((kOpsPerSec / peakKOps) * 100f).coerceIn(0f, 100f)
            } else {
              100f
            }

            val safetyViolation = asyncThermalViolation.get() ?: evaluateSafetyKillSwitch(telemetry)
            if (safetyViolation != null) {
              finalPhase = StressTestPhase.StoppedBySafety
              finalSafetyReason = safetyViolation
              workerJobs.forEach { it.cancel() }
              _state.update { current ->
                current.copy(
                  elapsedSeconds = second,
                  remainingSeconds = (duration.totalSeconds - second).coerceAtLeast(0),
                  currentKOpsPerSecond = kOpsPerSec,
                  peakKOpsPerSecond = peakKOps,
                  currentPerformancePercent = perfPercent,
                  currentBatteryTempCelsius = telemetry.batteryTempCelsius,
                  currentCurrentMa = telemetry.currentMilliAmps,
                  currentThermalLevel = telemetry.thermalLevel,
                  samples = collectedSamples.toList(),
                )
              }
              break
            }

            _state.update { current ->
              current.copy(
                elapsedSeconds = second,
                remainingSeconds = (duration.totalSeconds - second).coerceAtLeast(0),
                currentKOpsPerSecond = kOpsPerSec,
                peakKOpsPerSecond = peakKOps,
                currentPerformancePercent = perfPercent,
                currentBatteryTempCelsius = telemetry.batteryTempCelsius,
                currentCurrentMa = telemetry.currentMilliAmps,
                currentThermalLevel = telemetry.thermalLevel,
                samples = collectedSamples.toList(),
              )
            }
          }

          workerJobs.forEach { it.cancel() }
          coroutineContext.cancelChildren()

          val latestSnapshot = _state.value
          val computedSummary = buildSummary(
            samples = latestSnapshot.samples,
            plannedSeconds = duration.totalSeconds,
            workerThreadCount = workerCount,
            endReason = finalPhase,
            safetyReason = finalSafetyReason,
          )
          _state.update { current ->
            current.copy(
              phase = finalPhase,
              safetyReason = finalSafetyReason,
              summary = computedSummary,
            )
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } finally {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null && thermalListener != null) {
          runCatching { powerManager.removeThermalStatusListener(thermalListener) }
        }
        operationCounter.reset()
      }
    }
  }

  fun stopByUser() {
    stopActiveRun(targetPhase = StressTestPhase.StoppedByUser)
  }

  fun stopDueToBackground() {
    stopActiveRun(targetPhase = StressTestPhase.StoppedByBackground)
  }

  fun release() {
    runJob?.cancel()
    runJob = null
    operationCounter.reset()
  }

  private fun stopActiveRun(targetPhase: StressTestPhase) {
    val snapshot = _state.value
    if (snapshot.phase != StressTestPhase.Running) return

    runJob?.cancel()
    runJob = null
    operationCounter.reset()

    val summary = buildSummary(
      samples = snapshot.samples,
      plannedSeconds = snapshot.selectedDuration.totalSeconds,
      workerThreadCount = snapshot.workerThreadCount,
      endReason = targetPhase,
      safetyReason = null,
    )

    _state.update { current ->
      current.copy(
        phase = targetPhase,
        safetyReason = null,
        summary = summary,
      )
    }
  }

  private suspend fun runDeterministicWorkerLoop(workerIndex: Int) {
    val digest = runCatching { MessageDigest.getInstance("SHA-256") }.getOrNull()
    var batchCounter = 0
    if (digest != null) {
      val input = ByteArray(64) { i -> ((i * 31 + workerIndex * 17) and 0xFF).toByte() }
      val output = ByteArray(32)
      while (true) {
        kotlin.coroutines.coroutineContext.ensureActive()
        repeat(HASH_BATCH_SIZE) {
          digest.update(input)
          digest.digest(output, 0, output.size)
          // Feed output deterministically back into input to prevent dead-code elimination
          input[0] = (input[0].toInt() xor output[0].toInt()).toByte()
          input[15] = (input[15].toInt() xor output[15].toInt()).toByte()
          input[31] = (input[31].toInt() xor output[31].toInt()).toByte()
          input[63] = (input[63].toInt() xor output[23].toInt()).toByte()
        }
        operationCounter.add(HASH_BATCH_SIZE.toLong())
        batchCounter++
        if (batchCounter >= YIELD_EVERY_BATCHES) {
          batchCounter = 0
          yield()
        }
      }
    } else {
      // Deterministic floating-point fallback if SHA-256 provider is unavailable
      var acc = 1.0001 + workerIndex * 0.137
      while (true) {
        kotlin.coroutines.coroutineContext.ensureActive()
        repeat(FP_BATCH_SIZE) {
          acc = (acc * 1.0000003 + 0.314159265) % 1_000.0
          if (acc < 1.0) acc += 1.6180339
        }
        operationCounter.add(FP_BATCH_SIZE.toLong())
        batchCounter++
        if (batchCounter >= YIELD_EVERY_BATCHES) {
          batchCounter = 0
          yield()
        }
      }
    }
  }

  private fun readTelemetrySnapshot(): TelemetrySnapshot {
    val stickyBattery = runCatching {
      ContextCompat.registerReceiver(
        appContext,
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
    }.getOrNull()

    val tempTenths = stickyBattery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
      ?: Int.MIN_VALUE
    val batteryTempC = if (tempTenths != Int.MIN_VALUE && tempTenths in -400..1500) {
      tempTenths / 10f
    } else {
      null
    }

    val currentMa = runCatching {
      val batteryManager = appContext.getSystemService(BatteryManager::class.java) ?: return@runCatching null
      val microAmps = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
      if (microAmps == Int.MIN_VALUE) null else (microAmps / 1_000.0).roundToInt()
    }.getOrNull()

    val thermalLevel = readCurrentThermalLevel()

    return TelemetrySnapshot(
      batteryTempCelsius = batteryTempC,
      currentMilliAmps = currentMa,
      thermalLevel = thermalLevel,
    )
  }

  private fun readCurrentThermalLevel(): SystemThermalLevel {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return SystemThermalLevel.UnsupportedApi
    }
    val powerManager = appContext.getSystemService(PowerManager::class.java)
      ?: return SystemThermalLevel.UnsupportedApi
    return runCatching { mapThermalLevel(powerManager.currentThermalStatus) }
      .getOrDefault(SystemThermalLevel.Optimal)
  }

  private fun mapThermalLevel(status: Int): SystemThermalLevel {
    return when (status) {
      PowerManager.THERMAL_STATUS_NONE -> SystemThermalLevel.Optimal
      PowerManager.THERMAL_STATUS_LIGHT -> SystemThermalLevel.Light
      PowerManager.THERMAL_STATUS_MODERATE -> SystemThermalLevel.Moderate
      PowerManager.THERMAL_STATUS_SEVERE -> SystemThermalLevel.Severe
      PowerManager.THERMAL_STATUS_CRITICAL -> SystemThermalLevel.Critical
      PowerManager.THERMAL_STATUS_EMERGENCY -> SystemThermalLevel.Emergency
      PowerManager.THERMAL_STATUS_SHUTDOWN -> SystemThermalLevel.Shutdown
      else -> SystemThermalLevel.Optimal
    }
  }

  private fun evaluateSafetyKillSwitch(telemetry: TelemetrySnapshot): SafetyKillReason? {
    val temp = telemetry.batteryTempCelsius
    if (temp != null && temp > SAFETY_MAX_BATTERY_TEMP_C) {
      return SafetyKillReason.BatteryOverheat(
        temperatureCelsius = temp,
        thresholdCelsius = SAFETY_MAX_BATTERY_TEMP_C,
      )
    }
    if (isCriticalThermalLevel(telemetry.thermalLevel)) {
      return SafetyKillReason.SystemThermalThrottle(telemetry.thermalLevel)
    }
    return null
  }

  private fun isCriticalThermalLevel(level: SystemThermalLevel): Boolean {
    return level == SystemThermalLevel.Severe ||
      level == SystemThermalLevel.Critical ||
      level == SystemThermalLevel.Emergency ||
      level == SystemThermalLevel.Shutdown
  }

  private fun buildSummary(
    samples: List<StressTestSample>,
    plannedSeconds: Int,
    workerThreadCount: Int,
    endReason: StressTestPhase,
    safetyReason: SafetyKillReason?,
  ): StressTestSummary? {
    if (samples.isEmpty()) return null

    val throughputs = samples.map { it.kOpsPerSecond }
    val peak = throughputs.maxOrNull() ?: 0f
    val min = throughputs.minOrNull() ?: 0f
    val avg = throughputs.average().toFloat()

    val usedLastWindow = samples.size >= STABILITY_WINDOW_SECONDS
    val stability = if (peak > 0f) {
      val reference = if (usedLastWindow) {
        samples.takeLast(STABILITY_WINDOW_SECONDS).map { it.kOpsPerSecond }.average().toFloat()
      } else {
        min
      }
      ((reference / peak) * 100f).coerceIn(0f, 100f)
    } else {
      0f
    }

    val maxTempC = samples.mapNotNull { it.batteryTempCelsius }.maxOrNull()

    val validCurrents = samples.mapNotNull { it.currentMilliAmps }
    val negativeDischarge = validCurrents.filter { it < 0 }
    val peakCurrentDrawMa = when {
      negativeDischarge.isNotEmpty() -> negativeDischarge.minOrNull()?.let { abs(it) }
      validCurrents.isNotEmpty() -> validCurrents.maxOfOrNull { abs(it) }
      else -> null
    }

    return StressTestSummary(
      stabilityPercent = stability,
      usedLastWindowForStability = usedLastWindow,
      peakKOpsPerSecond = peak,
      averageKOpsPerSecond = avg,
      minKOpsPerSecond = min,
      maxBatteryTempCelsius = maxTempC,
      peakCurrentDrawMa = peakCurrentDrawMa,
      elapsedSeconds = samples.last().elapsedSeconds,
      plannedSeconds = plannedSeconds,
      workerThreadCount = workerThreadCount,
      endReason = endReason,
      safetyReason = safetyReason,
    )
  }

  companion object {
    const val SAFETY_MAX_BATTERY_TEMP_C: Float = 46.0f
    const val STABILITY_WINDOW_SECONDS: Int = 30
    private const val SAMPLE_INTERVAL_MS: Long = 1_000L
    private const val SAFETY_POLL_STEP_MS: Long = 200L
    private const val HASH_BATCH_SIZE: Int = 256
    private const val FP_BATCH_SIZE: Int = 1_024
    private const val YIELD_EVERY_BATCHES: Int = 8
  }
}

fun formatThroughput(
  kOpsPerSecond: Float,
  locale: Locale = Locale.forLanguageTag("pl-PL"),
): String {
  return when {
    kOpsPerSecond >= 1_000f -> String.format(locale, "%.2f MOps/s", kOpsPerSecond / 1_000f)
    kOpsPerSecond >= 100f -> String.format(locale, "%.0f kOps/s", kOpsPerSecond)
    else -> String.format(locale, "%.1f kOps/s", kOpsPerSecond)
  }
}

fun celsiusToUnitValue(
  celsius: Float,
  unit: TemperatureUnit,
): Float {
  return when (unit) {
    TemperatureUnit.Celsius -> celsius
    TemperatureUnit.Fahrenheit -> celsius * 9f / 5f + 32f
  }
}
