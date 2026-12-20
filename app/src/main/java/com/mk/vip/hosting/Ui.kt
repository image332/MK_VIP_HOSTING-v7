package com.mk.vip.hosting
import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.net.URL
import kotlin.math.*
import kotlin.random.Random

@Composable fun Bubbles() {
 val t by rememberInfiniteTransition(label = "b").animateFloat(0f, 1f, infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "t")
 val cols = listOf(Color(0xFF00E5FF), Color(0xFFFF2BD6), Color(0xFF8A5CFF), Color(0xFFFFC107), Color(0xFF00FF9D))
 val seeds = remember { List(26) { i -> val r = Random(i * 31 + 7); floatArrayOf(r.nextFloat(), r.nextFloat(), 0.025f + r.nextFloat() * 0.085f, r.nextFloat() * 6.28f) } }
 Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05010F), Color(0xFF0B0620), Color(0xFF020A14))))) {
  seeds.forEachIndexed { i, s ->
   val c = cols[i % cols.size]; val k = 1 + i % 3
   val y = ((s[1] - t * k) % 1f + 1f) % 1f
   val x = s[0] + 0.05f * sin(t * 6.2832f * (1 + i % 2) + s[3])
   val ctr = Offset(x * size.width, y * size.height); val rad = s[2] * size.minDimension
   drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.04f), c.copy(alpha = 0.30f)), center = ctr, radius = rad), rad, ctr)
   drawCircle(c.copy(alpha = 0.85f), rad, ctr, style = Stroke(2.5f))
   drawCircle(Color.White.copy(alpha = 0.55f), rad * 0.13f, Offset(ctr.x - rad * 0.4f, ctr.y - rad * 0.4f))
  }
 }
}

@Composable fun NeonTitle(size: Int = 40) {
 Column(horizontalAlignment = Alignment.CenterHorizontally) {
  Text("MK VIP", style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Black, color = Color(0xFFFFD54F), shadow = Shadow(Color(0xFFFFC107), Offset.Zero, 40f)))
  Text("HOSTING", style = TextStyle(fontSize = (size / 2).sp, letterSpacing = 10.sp, color = Color(0xFF00E5FF), shadow = Shadow(Color(0xFF00E5FF), Offset.Zero, 30f)))
 }
}

@Composable fun Boot(done: () -> Unit) {
 val ctx = LocalContext.current
 val msg by Engine.msg.collectAsState(); val err by Engine.err.collectAsState()
 fun go() { Engine.err.value = false; val i = Intent(ctx, HostService::class.java); if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i) }
 LaunchedEffect(Unit) {
  go()
  while (true) {
   val ok = withContext(Dispatchers.IO) { try { URL(Api.base.trimEnd('/') + "/health").readText().contains("ok") } catch (e: Exception) { false } }
   if (ok) { done(); break }; delay(1000)
  }
 }
 Box(Modifier.fillMaxSize().padding(28.dp), Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
  NeonTitle(46)
  Text(msg, textAlign = TextAlign.Center, color = if (err) Color(0xFFFF5252) else Color.White)
  if (err) Button({ go() }) { Text("RETRY") } else LinearProgressIndicator(Modifier.fillMaxWidth(0.7f), color = Color(0xFF00E5FF))
 } }
}
