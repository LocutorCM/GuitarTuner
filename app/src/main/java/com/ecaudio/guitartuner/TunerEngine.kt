package com.ecaudio.guitartuner
import kotlin.math.*

data class PitchResult(val hz: Double, val clarity: Double, val confidence: Double)
class TunerEngine(private val sampleRate: Int = 48000) {
 fun detect(input: ShortArray): PitchResult? {
  if (input.size < 4096) return null
  val x = DoubleArray(input.size) { input[it] / 32768.0 }
  val rms = sqrt(x.sumOf { it * it } / x.size)
  if (rms < 0.0035) return null
  val mean = x.average()
  for (i in x.indices) x[i] = (x[i] - mean) * (0.5 - 0.5 * cos(2.0 * Math.PI * i / (x.size - 1)))
  val minTau = (sampleRate / 1400.0).toInt().coerceAtLeast(2)
  val maxTau = (sampleRate / 65.0).toInt().coerceAtMost(x.size / 2)
  val diff = DoubleArray(maxTau + 1)
  for (tau in 1..maxTau) {
   var sum = 0.0
   for (i in 0 until x.size - tau) { val d = x[i] - x[i + tau]; sum += d * d }
   diff[tau] = sum
  }
  val cmnd = DoubleArray(maxTau + 1); cmnd[0] = 1.0
  var running = 0.0
  for (tau in 1..maxTau) { running += diff[tau]; cmnd[tau] = if (running > 0.0) diff[tau] * tau / running else 1.0 }
  var candidate = -1; var tau = minTau
  while (tau <= maxTau) {
   if (cmnd[tau] < 0.16) { while (tau + 1 <= maxTau && cmnd[tau + 1] < cmnd[tau]) tau++; candidate = tau; break }
   tau++
  }
  if (candidate < 0) { candidate = (minTau..maxTau).minByOrNull { cmnd[it] } ?: return null; if (cmnd[candidate] > 0.28) return null }
  val a = cmnd[(candidate - 1).coerceAtLeast(0)]; val b = cmnd[candidate]; val c = cmnd[(candidate + 1).coerceAtMost(maxTau)]
  val denom = a - 2.0 * b + c
  val shift = if (abs(denom) > 1e-12) (0.5 * (a - c) / denom).coerceIn(-0.5, 0.5) else 0.0
  val hz = sampleRate / (candidate + shift)
  if (!hz.isFinite() || hz !in 65.0..1400.0) return null
  val clarity = (1.0 - b).coerceIn(0.0, 1.0)
  if (clarity < 0.72) return null
  return PitchResult(hz, clarity, (clarity * min(1.0, rms / 0.025)).coerceIn(0.0, 1.0))
 }
}
class PitchSmoother {
 private val history = ArrayDeque<Double>(); private var smoothed: Double? = null
 fun reset() { history.clear(); smoothed = null }
 fun push(hz: Double): Double {
  history.addLast(hz); while (history.size > 5) history.removeFirst()
  val median = history.sorted()[history.size / 2]; val previous = smoothed
  smoothed = if (previous == null || abs(1200.0 * ln(median / previous) / ln(2.0)) > 180.0) median else previous * 0.72 + median * 0.28
  return smoothed!!
 }
}