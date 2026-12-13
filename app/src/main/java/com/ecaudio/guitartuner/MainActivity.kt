package com.ecaudio.guitartuner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlin.math.*

private val bg = Color(0xFF070B14)
private val panel = Color(0xFF101827)
private val cyan = Color(0xFF00E5FF)
private val purple = Color(0xFFB65CFF)
private val green = Color(0xFF39FF9C)
private val muted = Color(0xFF8292A8)

class MainActivity : ComponentActivity() {
 private var pendingStart: (() -> Unit)? = null
 private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) pendingStart?.invoke() }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  window.statusBarColor = android.graphics.Color.rgb(7, 11, 20)
  window.navigationBarColor = android.graphics.Color.rgb(7, 11, 20)
  setContent {
   MaterialTheme(colorScheme = darkColorScheme(background = bg, surface = panel, primary = cyan)) {
    TunerScreen(
     hasPermission = { ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
     askPermission = { action -> pendingStart = action; permission.launch(Manifest.permission.RECORD_AUDIO) }
    )
   }
  }
 }
}

@Composable
private fun TunerScreen(hasPermission: () -> Boolean, askPermission: (() -> Unit) -> Unit) {
 var active by remember { mutableStateOf(false) }
 var pitch by remember { mutableStateOf<PitchResult?>(null) }
 var error by remember { mutableStateOf("") }
 var mode by remember { mutableStateOf("STANDARD") }
 var reference by remember { mutableFloatStateOf(440f) }
 var audio by remember { mutableStateOf<AudioTuner?>(null) }
 val scope = rememberCoroutineScope()
 val strings = listOf("E2", "A2", "D3", "G3", "B3", "E4")
 val standard = listOf(82.4069, 110.0, 146.832, 195.998, 246.942, 329.628)
 val targets = when (mode) {
  "DROP D" -> listOf(73.416, 110.0, 146.832, 195.998, 246.942, 329.628)
  "DROP C" -> listOf(65.406, 98.0, 130.813, 174.614, 220.0, 293.665)
  else -> standard
 }
 val p = pitch
 val noteData = remember(p, mode, reference) {
  if (p == null) null else {
   val midi = (69.0 + 12.0 * ln(p.hz / reference) / ln(2.0)).roundToInt()
   val names = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
   val name = names[(midi % 12 + 12) % 12] + (midi / 12 - 1)
   val target = if (mode == "CROMÁTICO") reference * 2.0.pow((midi - 69) / 12.0)
    else targets.minByOrNull { abs(1200.0 * ln(p.hz / it) / ln(2.0)) } ?: targets[0]
   Triple(name, 1200.0 * ln(p.hz / target) / ln(2.0), target)
  }
 }
 val cents = noteData?.second ?: 0.0
 val inTune = p != null && abs(cents) <= 5.0
 val needle by animateFloatAsState(if (p == null) 0f else cents.toFloat().coerceIn(-50f, 50f), label = "needle")
 DisposableEffect(Unit) { onDispose { audio?.stop() } }

 Column(Modifier.fillMaxSize().background(bg).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) {
    Text("EC AUDIO", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
    Text("GUITAR TUNER", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
   }
   Text(if (active) "● LIVE" else "● STANDBY", color = if (active) green else muted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.border(1.dp, cyan.copy(alpha = .4f), RoundedCornerShape(30.dp)).padding(12.dp))
  }
  Spacer(Modifier.height(16.dp))
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
   listOf("STANDARD", "DROP D", "DROP C", "CROMÁTICO").forEach { item ->
    val selected = mode == item
    Surface(onClick = { mode = item; pitch = null }, color = if (selected) cyan.copy(alpha = .14f) else panel,
     shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).border(1.dp, if (selected) cyan else Color.Transparent, RoundedCornerShape(10.dp))) {
     Text(item, Modifier.padding(vertical = 12.dp), color = if (selected) cyan else muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
   }
  }
  Spacer(Modifier.height(14.dp))
  Column(Modifier.weight(1f).fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF122238), Color(0xFF0A111D))), RoundedCornerShape(26.dp))
   .border(1.dp, cyan.copy(alpha = .22f), RoundedCornerShape(26.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
   verticalArrangement = Arrangement.Center) {
   Text("PITCH DETECTION", color = muted, fontSize = 10.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Bold)
   Spacer(Modifier.height(6.dp))
   Text(noteData?.first ?: "—", color = if (inTune) green else Color.White, fontSize = 68.sp, fontWeight = FontWeight.Black)
   Text(if (p == null) "TOCA INICIAR Y PULSA UNA CUERDA" else if (inTune) "PERFECTAMENTE AFINADA" else if (cents < 0) "GRAVE · APRIETA LA CUERDA" else "AGUDA · AFLOJA LA CUERDA",
    color = if (inTune) green else cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
   Spacer(Modifier.height(12.dp))
   TuningGauge(needle, p != null, inTune)
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text("♭  -50", color = muted, fontSize = 11.sp)
    Text("0 CENTS", color = green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Text("+50  ♯", color = muted, fontSize = 11.sp)
   }
   Spacer(Modifier.height(14.dp))
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    MetricCard("FRECUENCIA", p?.let { "%.2f Hz".format(it.hz) } ?: "—", cyan, Modifier.weight(1f))
    MetricCard("CONFIANZA", p?.let { (it.confidence * 100).roundToInt().toString() + "%" } ?: "—", purple, Modifier.weight(1f))
   }
   Spacer(Modifier.height(12.dp))
   Text("REFERENCIA A4 · " + reference.toInt() + " Hz", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
   Slider(value = reference, onValueChange = { reference = it }, valueRange = 430f..450f,
    colors = SliderDefaults.colors(thumbColor = cyan, activeTrackColor = cyan))
  }
  Spacer(Modifier.height(12.dp))
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   strings.forEachIndexed { index, string ->
    val near = p != null && mode != "CROMÁTICO" && abs(1200.0 * ln(p.hz / targets[index]) / ln(2.0)) < 80
    Surface(color = if (near) cyan.copy(alpha = .15f) else panel, shape = RoundedCornerShape(10.dp),
     modifier = Modifier.weight(1f).border(1.dp, if (near) cyan else Color(0xFF26364A), RoundedCornerShape(10.dp))) {
     Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text((index + 1).toString(), color = muted, fontSize = 9.sp)
      Text(string, color = if (near) cyan else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
     }
    }
   }
  }
  Spacer(Modifier.height(12.dp))
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) {
    Text("ENTRADA: MICRÓFONO", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    Text("USB audio compatible según dispositivo", color = muted, fontSize = 9.sp)
   }
   Button(onClick = {
    if (active) { audio?.stop(); active = false; pitch = null }
    else {
     val begin = {
      error = ""; active = true
      val tuner = AudioTuner({ pitch = it }, { error = it; active = false })
      audio = tuner
      scope.launch { tuner.start() }
      Unit
     }
     if (hasPermission()) begin() else askPermission(begin)
    }
   }, colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF34203D) else cyan,
    contentColor = if (active) purple else bg), shape = RoundedCornerShape(13.dp)) {
    Text(if (active) "DETENER" else "INICIAR", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
   }
  }
  if (error.isNotBlank()) Text(error, color = Color(0xFFFF6584), fontSize = 10.sp)
  Text("CONSEJO: toca una sola cuerda y silencia las demás", color = muted, fontSize = 9.sp)
 }
}

@Composable
private fun MetricCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
 Column(modifier.background(Color(0xFF0A1220), RoundedCornerShape(14.dp)).border(1.dp, accent.copy(alpha = .25f), RoundedCornerShape(14.dp)).padding(12.dp)) {
  Text(label, color = muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
  Spacer(Modifier.height(5.dp))
  Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
 }
}

@Composable
private fun TuningGauge(cents: Float, hasSignal: Boolean, inTune: Boolean) {
 Canvas(Modifier.fillMaxWidth().height(130.dp)) {
  val center = Offset(size.width / 2, size.height * .83f)
  val radius = size.width * .39f
  val rect = androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
  drawArc(Color(0xFF26364A), 180f, 180f, false, rect.topLeft, rect.size, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
  drawArc(cyan.copy(alpha = .6f), 180f, 72f, false, rect.topLeft, rect.size, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
  drawArc(green.copy(alpha = .85f), 234f, 12f, false, rect.topLeft, rect.size, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
  for (i in 0..20) {
   val angle = Math.toRadians(180.0 + i * 9.0)
   val inner = radius * .83f
   val outer = if (i % 5 == 0) radius * .69f else radius * .75f
   val start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner)
   val end = Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer)
   drawLine(if (i == 10) green else muted.copy(alpha = .7f), start, end, if (i % 5 == 0) 2.dp.toPx() else 1.dp.toPx())
  }
  if (hasSignal) {
   val angle = Math.toRadians(180.0 + ((cents + 50f) / 100f * 180f))
   val tip = Offset(center.x + cos(angle).toFloat() * radius * .78f, center.y + sin(angle).toFloat() * radius * .78f)
   val color = if (inTune) green else cyan
   drawLine(color, center, tip, 4.dp.toPx(), cap = StrokeCap.Round)
   drawCircle(color, 7.dp.toPx(), center)
   drawCircle(color.copy(alpha = .18f), 15.dp.toPx(), center)
  } else drawCircle(muted.copy(alpha = .5f), 5.dp.toPx(), center)
 }
}