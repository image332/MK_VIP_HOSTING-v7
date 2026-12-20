package com.mk.vip.hosting
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.*
import java.net.*

object Api {
 lateinit var sp: SharedPreferences
 fun init(c: Context) { sp = c.getSharedPreferences("mk", 0) }
 var base: String get() = sp.getString("base2", DEFAULT_BASE)!!; set(v) { sp.edit().putString("base2", v).apply() }
 var token: String get() = sp.getString("tok", "")!!; set(v) { sp.edit().putString("tok", v).apply() }
 var fb: String get() = sp.getString("fb", "")!!; set(v) { sp.edit().putString("fb", v).apply() }
 const val DEFAULT_BASE = "http://127.0.0.1:8080"
 private suspend fun raw(m: String, p: String, body: ByteArray?, ct: String): Pair<Int, String> = withContext(Dispatchers.IO) {
  try {
   val c = URL(base.trimEnd('/') + p).openConnection() as HttpURLConnection
   c.requestMethod = m; c.connectTimeout = 15000; c.readTimeout = 120000
   if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
   if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", ct); c.outputStream.use { it.write(body) } }
   val code = c.responseCode
   val s = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
   code to s
  } catch (e: Exception) { 0 to """{"error":"Server unreachable: ${e.message?.replace("\"", "'")}"}""" }
 }
 suspend fun ensure() {
  if (token.isNotEmpty()) return
  val id = sp.getString("uid", null) ?: ("u" + java.util.UUID.randomUUID().toString().replace("-", "").take(20)).also { sp.edit().putString("uid", it).apply() }
  val pw = sp.getString("pw", null) ?: java.util.UUID.randomUUID().toString().replace("-", "").also { sp.edit().putString("pw", it).apply() }
  val b = JSONObject().put("username", id).put("password", pw).toString().toByteArray()
  var r = raw("POST", "/api/login", b, "application/json")
  if (r.first != 200) r = raw("POST", "/api/register", b, "application/json")
  if (r.first == 200) token = JSONObject(r.second).getString("token")
 }
 suspend fun call(m: String, p: String, body: ByteArray? = null, ct: String = "application/json"): Pair<Int, String> {
  ensure(); val r = raw(m, p, body, ct)
  if (r.first == 401) { token = ""; ensure(); return raw(m, p, body, ct) }
  return r
 }
 suspend fun j(m: String, p: String, o: JSONObject? = null) = call(m, p, o?.toString()?.toByteArray())
 fun err(s: String) = try { JSONObject(s).optString("error", s) } catch (e: Exception) { s }
}

class MainActivity : ComponentActivity() {
 override fun onCreate(b: Bundle?) {
  super.onCreate(b); Api.init(this)
  setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFFC107), background = Color(0xFF0D0D12), surface = Color(0xFF16161D))) { Box(Modifier.fillMaxSize()) { Bubbles(); Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Color.White) { App() } } } }
 }
}

@Composable fun App() {
 var upd by remember { mutableStateOf<JSONObject?>(null) }
 var ready by remember { mutableStateOf(!Api.base.contains("127.0.0.1")) }
 val ctx = LocalContext.current
 LaunchedEffect(Unit) {
  if (Api.fb.isNotEmpty()) upd = withContext(Dispatchers.IO) {
   try { val o = JSONObject(URL(Api.fb.trimEnd('/') + "/update.json").readText()); if (o.optBoolean("enabled")) o else null } catch (e: Exception) { null }
  }
 }
 upd?.let { u ->
  val mand = u.optBoolean("mandatory")
  AlertDialog(onDismissRequest = { if (!mand) upd = null }, title = { Text(u.optString("title")) }, text = { Text(u.optString("message")) },
   confirmButton = { TextButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.optString("url")))) }) { Text("UPDATE") } },
   dismissButton = if (mand) null else { { TextButton({ upd = null }) { Text("LATER") } } })
 }
 if (!ready) Boot { ready = true } else Home()
}

@Composable fun Home() {
 var tab by remember { mutableStateOf(0) }; var sel by remember { mutableStateOf<String?>(null) }
 Scaffold(containerColor = Color.Transparent, contentColor = Color.White, bottomBar = { NavigationBar(containerColor = Color(0xCC0B0620)) {
  listOf("Projects", "Upload", "Account").forEachIndexed { i, t -> NavigationBarItem(tab == i && sel == null, { tab = i; sel = null }, icon = { Text(listOf("▤", "⬆", "☺")[i]) }, label = { Text(t) }) } } }) { pad ->
  Box(Modifier.padding(pad).fillMaxSize().padding(12.dp)) {
   val s = sel
   if (s != null) Detail(s) { sel = null } else when (tab) { 0 -> Projects { sel = it }; 1 -> Upload { tab = 0 }; else -> Account() }
  }
 }
}

@Composable fun Projects(open: (String) -> Unit) {
 var list by remember { mutableStateOf(JSONArray()) }; var err by remember { mutableStateOf("") }
 LaunchedEffect(Unit) { while (true) { val (c, s) = Api.j("GET", "/api/projects"); if (c == 200) { list = JSONArray(s); err = "" } else err = Api.err(s); delay(3000) } }
 var srv by remember { mutableStateOf(Api.base) }
 Column { NeonTitle(30); Text("Premium Python & JS Hosting", fontSize = 12.sp, letterSpacing = 2.sp, color = Color(0xFF00E5FF))
  Spacer(Modifier.height(10.dp))
  if (err.isNotEmpty()) { Text(err, color = Color.Red, fontSize = 12.sp); OutlinedTextField(srv, { srv = it; Api.base = it.trim() }, label = { Text("Server URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(list.length()) { i ->
   val o = list.getJSONObject(i); val st = o.getString("status")
   Card(Modifier.fillMaxWidth().clickable { open(o.getString("id")) }, colors = CardDefaults.cardColors(containerColor = Color(0xCC140C2A)), border = BorderStroke(1.dp, Color(0x6600E5FF))) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(o.getString("name"), fontWeight = FontWeight.Bold); Text("${o.getString("lang")} • ${o.getString("entry")}", fontSize = 12.sp) }
    Text(st.uppercase(), color = when (st) { "running" -> Color(0xFF4CAF50); "crashed" -> Color.Red; "installing" -> Color(0xFFFFC107); else -> Color.Gray }, fontWeight = FontWeight.Bold) } } } } }
}

@Composable fun Upload(done: () -> Unit) {
 val ctx = LocalContext.current; val sc = rememberCoroutineScope()
 var name by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("Upload .py / .js / .zip. All required modules install automatically.") }
 val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
  if (uri != null) sc.launch {
   msg = "Uploading..."
   val fn = ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> c.moveToFirst(); c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) } ?: "main.py"
   val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.readBytes() }
   val (c, s) = Api.call("POST", "/api/projects?name=${URLEncoder.encode(name.ifBlank { fn }, "UTF-8")}&filename=${URLEncoder.encode(fn, "UTF-8")}", bytes, "application/octet-stream")
   if (c == 200) { msg = "Uploaded. Dependencies installing - open the project to see logs."; done() } else msg = Api.err(s)
  }
 }
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
  Text("Upload Project", fontSize = 22.sp, fontWeight = FontWeight.Bold)
  OutlinedTextField(name, { name = it }, label = { Text("Project name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
  Button({ pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("CHOOSE FILE / ZIP") }
  Text(msg)
 }
}

@Composable fun Detail(id: String, back: () -> Unit) {
 val sc = rememberCoroutineScope()
 var p by remember { mutableStateOf(JSONObject()) }; var log by remember { mutableStateOf("") }; var which by remember { mutableStateOf("run") }
 var files by remember { mutableStateOf(JSONArray()) }; var entry by remember { mutableStateOf("") }; var env by remember { mutableStateOf("") }
 var open by remember { mutableStateOf<String?>(null) }; var content by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }
 suspend fun refresh() {
  val (c, s) = Api.j("GET", "/api/projects/$id"); if (c == 200) { p = JSONObject(s); if (entry.isEmpty()) entry = p.optString("entry") }
  val (c2, s2) = Api.j("GET", "/api/projects/$id/logs?which=$which"); if (c2 == 200) log = JSONObject(s2).optString("log")
  val (c3, s3) = Api.j("GET", "/api/projects/$id/files"); if (c3 == 200) files = JSONArray(s3)
 }
 LaunchedEffect(which) { while (true) { refresh(); delay(2000) } }
 fun act(a: String) = sc.launch { val (c, s) = Api.j("POST", "/api/projects/$id/$a"); msg = if (c == 200) "" else Api.err(s); refresh() }
 Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically) { TextButton(back) { Text("← Back") }; Text(p.optString("name"), fontWeight = FontWeight.Bold, fontSize = 20.sp) }
  Text("Status: ${p.optString("status")}  •  ${p.optString("lang")}  •  PID ${p.opt("pid")}")
  Text(msg, color = Color.Red)
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Button({ act("start") }) { Text("START") }; Button({ act("stop") }) { Text("STOP") }; Button({ act("restart") }) { Text("RESTART") } }
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { OutlinedButton({ act("install"); which = "install" }) { Text("INSTALL DEPS") }
   OutlinedButton({ sc.launch { Api.j("DELETE", "/api/projects/$id"); back() } }) { Text("DELETE", color = Color.Red) } }
  Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(entry, { entry = it }, label = { Text("Entry file") }, modifier = Modifier.weight(1f), singleLine = true)
   Button({ sc.launch { val (c, s) = Api.j("PUT", "/api/projects/$id/config", JSONObject().put("entry", entry)); msg = if (c == 200) "Saved" else Api.err(s) } }) { Text("SAVE") } }
  OutlinedTextField(env, { env = it }, label = { Text("Env, one per line e.g. BOT_TOKEN=123:ABC (saved: ${p.optJSONArray("envKeys")?.join(",") ?: ""})") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
  Button({ sc.launch { val o = JSONObject(); env.lines().filter { "=" in it }.forEach { o.put(it.substringBefore("=").trim(), it.substringAfter("=")) }
   val (c, s) = Api.j("PUT", "/api/projects/$id/config", JSONObject().put("env", o)); msg = if (c == 200) "Env saved" else Api.err(s); env = "" } }) { Text("SAVE ENV") }
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FilterChip(which == "run", { which = "run" }, { Text("Live logs") }); FilterChip(which == "install", { which = "install" }, { Text("Install logs") }) }
  val clip = LocalClipboardManager.current; val ls = rememberScrollState()
  LaunchedEffect(log) { ls.scrollTo(ls.maxValue) }
  Button({ clip.setText(AnnotatedString(log)); msg = "Logs copied to clipboard" }) { Text("COPY LOGS") }
  SelectionContainer { Text(log.takeLast(20000).ifEmpty { "(no logs yet)" }, color = Color(0xFFB9F6CA), fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).background(Color(0xFF05060A)).verticalScroll(ls).padding(8.dp)) }
  Text("Files", fontWeight = FontWeight.Bold)
  for (i in 0 until files.length()) { val f = files.getJSONObject(i).getString("path")
   Row(verticalAlignment = Alignment.CenterVertically) { Text(f, Modifier.weight(1f).clickable { sc.launch { val (c, s) = Api.j("GET", "/api/projects/$id/file?path=${URLEncoder.encode(f, "UTF-8")}"); if (c == 200) { open = f; content = JSONObject(s).optString("content") } else msg = Api.err(s) } }, fontSize = 13.sp)
    TextButton({ sc.launch { Api.j("DELETE", "/api/projects/$id/file?path=${URLEncoder.encode(f, "UTF-8")}"); refresh() } }) { Text("✕", color = Color.Red) } } }
  open?.let { f -> OutlinedTextField(content, { content = it }, label = { Text(f) }, modifier = Modifier.fillMaxWidth(), minLines = 4)
   Button({ sc.launch { val (c, s) = Api.call("PUT", "/api/projects/$id/file?path=${URLEncoder.encode(f, "UTF-8")}", content.toByteArray(), "text/plain"); msg = if (c == 200) "File saved" else Api.err(s) } }) { Text("SAVE FILE") } }
 }
}

@Composable fun Account() {
 val sc = rememberCoroutineScope()
 var me by remember { mutableStateOf(JSONObject()) }; var users by remember { mutableStateOf(JSONArray()) }
 var base by remember { mutableStateOf(Api.base) }; var fb by remember { mutableStateOf(Api.fb) }
 suspend fun load() { val (c, s) = Api.j("GET", "/api/me"); if (c == 200) me = JSONObject(s)
  if (me.optBoolean("admin")) { val (c2, s2) = Api.j("GET", "/api/admin/users"); if (c2 == 200) users = JSONArray(s2) } }
 LaunchedEffect(Unit) { load() }
 Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  Text("Account", fontSize = 22.sp, fontWeight = FontWeight.Bold)
  Text("${me.optString("username")}  •  ${if (me.optBoolean("admin")) "ADMIN" else if (me.optBoolean("premium")) "PREMIUM" else "FREE"}")
  me.optJSONObject("limits")?.let { Text("Limits: ${it.optInt("projects")} projects, ${it.optInt("running")} running, ${it.optInt("mb")} MB  (used ${me.optInt("usedMB")} MB)") }
  if (me.optLong("expiry") > 0) Text("Subscription expiry: " + java.util.Date(me.optLong("expiry")))
  Text("Settings", fontWeight = FontWeight.Bold)
  OutlinedTextField(base, { base = it }, label = { Text("Backend URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
  OutlinedTextField(fb, { fb = it }, label = { Text("Firebase Realtime DB URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
  Button({ Api.base = base.trim(); Api.fb = fb.trim() }) { Text("SAVE SETTINGS") }
  if (me.optBoolean("admin")) { Text("Admin - users", fontWeight = FontWeight.Bold)
   for (i in 0 until users.length()) { val u = users.getJSONObject(i); val n = u.getString("name")
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xCC140C2A)), border = BorderStroke(1.dp, Color(0x6600E5FF))) { Column(Modifier.padding(10.dp)) { Text("$n  projects=${u.getInt("projects")} premium=${u.getBoolean("premium")} banned=${u.getBoolean("banned")}")
     Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      TextButton({ sc.launch { Api.j("POST", "/api/admin/user", JSONObject().put("username", n).put("banned", !u.getBoolean("banned"))); load() } }) { Text(if (u.getBoolean("banned")) "UNBAN" else "BAN") }
      TextButton({ sc.launch { Api.j("POST", "/api/admin/user", JSONObject().put("username", n).put("premium", !u.getBoolean("premium")).put("expiry", System.currentTimeMillis() + 30L * 86400000)); load() } }) { Text(if (u.getBoolean("premium")) "REMOVE PREMIUM" else "GIVE 30d PREMIUM") } } } } } }
 }
}
