package com.mk.vip.hosting
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import android.system.Os
import java.io.File
import java.util.zip.GZIPInputStream
import java.net.*

/** Runs the hosting backend INSIDE the app: proot + Alpine Linux (downloaded once) + node/python from apk. */
object Engine {
 val msg = MutableStateFlow("Starting engine...")
 val err = MutableStateFlow(false)
 @Volatile var started = false
 val PROOT = listOf(
  "https://github.com/proot-me/proot/releases/download/v5.3.0/proot-v5.3.0-aarch64-static",
  "https://github.com/proot-me/proot/releases/download/v5.4.0/proot-v5.4.0-aarch64-static")
 const val ROOTFS = "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/alpine-minirootfs-3.20.3-aarch64.tar.gz"

 private fun dl(urls: List<String>, out: File, label: String): Boolean {
  for (u in urls) try {
   val c = URL(u).openConnection() as HttpURLConnection
   c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
   if (c.responseCode != 200) continue
   val total = c.contentLength.toLong(); var n = 0L
   c.inputStream.use { i -> out.outputStream().use { o -> val b = ByteArray(65536)
    while (true) { val r = i.read(b); if (r < 0) break; o.write(b, 0, r); n += r
     msg.value = "$label ${n / 1048576} MB" + if (total > 0) " / ${total / 1048576} MB" else "" } } }
   if (out.length() > 300000) return true
  } catch (e: Exception) { }
  return false
 }

 @Volatile var flags: List<String> = listOf("-0", "--link2symlink")
 @Volatile var noSec = true
 private fun probe(ctx: Context): String {
  val rep = StringBuilder(); val log = File(File(ctx.filesDir, "eng"), "engine.log")
  for (ns in listOf(true, false)) for (f in listOf(listOf("-0", "--link2symlink"), listOf("-0"), listOf("--link2symlink"), listOf<String>())) {
   flags = f; noSec = ns; log.delete()
   val rc = try { sh(ctx, "ls / >/dev/null 2>&1 && echo MKOK", false) } catch (e: Exception) { rep.append("[ex ${e.message?.take(50)}] "); -1 }
   val out = if (log.exists()) log.readText().trim().take(50) else ""
   if (rc == 0 && out.contains("MKOK")) return "ok"
   rep.append("[${f.size}/${if (ns) "s" else "n"} rc=$rc $out] ")
  }
  flags = listOf("-v", "3", "-0"); noSec = true; log.delete()
  val vrc = try { sh(ctx, "ls /", false) } catch (e: Exception) { -1 }
  rep.append("VERB rc=$vrc: " + (if (log.exists()) log.readLines().filter { it.isNotBlank() }.takeLast(6).joinToString("|").take(300) else ""))
  return rep.toString().takeLast(600)
 }

 private fun sh(ctx: Context, script: String, show: Boolean): Int {
  val base = File(ctx.filesDir, "eng"); val tmp = File(base, "tmp").apply { mkdirs() }; File(base, "data").mkdirs()
  val pb = ProcessBuilder(listOf(File(base, "proot").path) + flags + listOf("-r", File(base, "rootfs").path,
   "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", File(base, "data").path + ":/data", "-w", "/root", "/bin/sh", "-c", script))
  pb.environment().apply { clear(); put("PROOT_TMP_DIR", tmp.path); if (noSec) put("PROOT_NO_SECCOMP", "1"); put("HOME", "/root")
   put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"); put("TMPDIR", "/tmp") }
  pb.redirectErrorStream(true)
  val p = pb.start(); val log = File(base, "engine.log")
  p.inputStream.bufferedReader().forEachLine { l -> log.appendText(l + "\n"); if (show && l.isNotBlank()) msg.value = l.trim().take(80) }
  return p.waitFor()
 }

 fun run(ctx: Context) {
  if (started) return; started = true; err.value = false
  Thread {
   try { setup(ctx); serve(ctx) } catch (e: Exception) { msg.value = "Error: ${e.message}"; err.value = true; started = false }
  }.start()
 }

 private fun setup(ctx: Context) {
  val base = File(ctx.filesDir, "eng").apply { mkdirs() }; val root = File(base, "rootfs"); val proot = File(base, "proot")
  if (!proot.exists() || proot.length() < 300000) {
   if (!dl(PROOT, proot, "Downloading runtime")) throw Exception("runtime download failed - check internet and retry")
   proot.setExecutable(true, false)
  }
  if (File(base, "ready").exists()) return
  if (!File(root, "bin/busybox").exists()) {
   val tgz = File(base, "rootfs.tgz")
   if (!tgz.exists() || tgz.length() < 1000000) { if (!dl(listOf(ROOTFS), tgz, "Downloading Linux")) throw Exception("Linux download failed - check internet and retry") }
   root.deleteRecursively(); root.mkdirs(); msg.value = "Extracting Linux..."
   try { untar(tgz, root) } catch (e: Exception) { tgz.delete(); root.deleteRecursively(); throw Exception("extract failed: ${e.message}") }
   if (!File(root, "bin/busybox").exists()) { tgz.delete(); throw Exception("extract failed: busybox missing") }
   tgz.delete()
  }
  File(root, "etc/resolv.conf").writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
  msg.value = "Testing runtime..."
  val pr = probe(ctx); if (pr != "ok") throw Exception("proot cannot run: $pr")
  File(root, "etc/apk").mkdirs()
  File(root, "etc/apk/repositories").writeText("http://dl-cdn.alpinelinux.org/alpine/v3.20/main\nhttp://dl-cdn.alpinelinux.org/alpine/v3.20/community\n")
  File(base, "engine.log").delete()
  msg.value = "Installing Node.js & Python (first time only, a few minutes)..."
  val rc = sh(ctx, "echo S; ls -l /sbin/apk 2>&1; apk --version 2>&1; echo V=\$?; wget -T 20 -O /dev/null http://dl-cdn.alpinelinux.org/alpine/v3.20/main/aarch64/APKINDEX.tar.gz 2>&1 | tail -n 2; echo W=\$?; apk update 2>&1; echo U=\$?; apk del unzip >/dev/null 2>&1; apk add --no-cache nodejs npm python3 py3-pip ca-certificates 2>&1; R=\$?; echo A=\$R; node -v && python3 -V && python3 -m pip --version; exit \$?", true)
  if (rc != 0) {
   val tail = try { File(base, "engine.log").readLines().filter { it.isNotBlank() }.takeLast(8).joinToString(" | ").take(420) } catch (e: Exception) { "" }
   throw Exception("package install failed rc=$rc: $tail")
  }
  File(base, "ready").writeText("1")
 }

 private fun untar(tgz: File, dest: File) {
  val root = dest.canonicalPath
  GZIPInputStream(tgz.inputStream().buffered(1 shl 16)).use { ins ->
   val h = ByteArray(512); var longName: String? = null
   fun rd(b: ByteArray, n: Int): Boolean { var o = 0; while (o < n) { val r = ins.read(b, o, n - o); if (r < 0) return false; o += r }; return true }
   fun skip(n: Long) { var left = n; val b = ByteArray(8192); while (left > 0) { val r = ins.read(b, 0, minOf(left, 8192L).toInt()); if (r < 0) break; left -= r } }
   fun str(o: Int, l: Int) = String(h, o, l, Charsets.UTF_8).trimEnd('\u0000')
   fun num(o: Int, l: Int) = String(h, o, l).trim { it == '\u0000' || it == ' ' }.toLongOrNull(8) ?: 0L
   while (rd(h, 512)) {
    if (h.all { it == 0.toByte() }) break
    var name = str(0, 100); val pre = str(345, 155); if (pre.isNotEmpty()) name = "$pre/$name"
    val size = num(124, 12); val mode = num(100, 8).toInt().let { if (it == 0) 493 else it }; val type = h[156].toInt().toChar(); val link = str(157, 100)
    val pad = (512 - size % 512) % 512
    if (type == 'L') { val b = ByteArray(size.toInt()); rd(b, b.size); longName = String(b).trimEnd('\u0000'); skip(pad); continue }
    if (type == 'x' || type == 'g') { skip(size + pad); continue }
    if (longName != null) { name = longName!!; longName = null }
    name = name.removePrefix("./").trimStart('/')
    if (name.isEmpty() || name == ".") { skip(size + pad); continue }
    val f = File(dest, name)
    if (!f.canonicalFile.parentFile!!.path.startsWith(root) && f.parentFile!!.canonicalPath != root) throw Exception("unsafe path")
    when (type) {
     '5' -> { f.mkdirs(); try { Os.chmod(f.path, mode or 448) } catch (e: Exception) { } }
     '2' -> { f.parentFile?.mkdirs(); f.delete(); Os.symlink(link, f.path) }
     '1' -> { f.parentFile?.mkdirs(); val t = File(dest, link.removePrefix("./")); if (t.exists()) { f.delete(); t.copyTo(f, true); try { Os.chmod(f.path, mode or 384) } catch (e: Exception) { } } }
     '0', '\u0000' -> { f.parentFile?.mkdirs(); f.delete()
      f.outputStream().use { o -> var left = size; val b = ByteArray(65536); while (left > 0) { val r = ins.read(b, 0, minOf(left, 65536L).toInt()); if (r < 0) throw Exception("truncated"); o.write(b, 0, r); left -= r } }
      try { Os.chmod(f.path, mode or 384) } catch (e: Exception) { }
      skip(pad); continue }
     else -> { skip(size) }
    }
    skip(pad)
   }
  }
 }

 private fun serve(ctx: Context) {
  val base = File(ctx.filesDir, "eng"); val root = File(base, "rootfs")
  File(root, "srv").mkdirs()
  ctx.assets.open("server.js").use { i -> File(root, "srv/server.js").outputStream().use { o -> i.copyTo(o) } }
  msg.value = "Starting hosting server..."
  sh(ctx, "HOST=127.0.0.1 PORT=8080 DATA_DIR=/data exec node /srv/server.js", false)
  started = false; err.value = true; msg.value = "Server stopped - tap retry"
 }
}
