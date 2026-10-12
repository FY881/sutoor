package app.sutoor.reader.sync

import app.sutoor.reader.data.BookFormat
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * [track-a] #119 Send books from a computer's browser over Wi-Fi: a tiny HTTP server on the phone (LAN only, no
 * cloud) serving one drag-and-drop page. Each session has a random 6-character key in the URL, so other people on
 * the same network cannot upload. Files land in [inbox] and are handed to [onReceived] for import.
 */
class WifiTransfer(private val inbox: File, private val onReceived: (File) -> Unit) {
    val key: String = Http.randomKey()
    @Volatile var port: Int = 0; private set
    private val running = AtomicBoolean(false)
    private var server: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4)
    @Volatile var received: List<String> = emptyList(); private set
    var onChange: (() -> Unit)? = null

    fun start(): Int {
        if (running.getAndSet(true)) return port
        inbox.mkdirs()
        val s = (8080..8099).firstNotNullOfOrNull { p -> runCatching { ServerSocket(p, 8) }.getOrNull() } ?: ServerSocket(0, 8)
        server = s; port = s.localPort
        Thread({
            while (running.get()) {
                val sock = runCatching { s.accept() }.getOrNull() ?: break
                pool.execute { runCatching { handle(sock) }; runCatching { sock.close() } }
            }
        }, "sutoor-wifi").apply { isDaemon = true }.start()
        return port
    }

    fun stop() { running.set(false); runCatching { server?.close() }; pool.shutdownNow() }

    private fun handle(sock: Socket) {
        sock.soTimeout = 60_000
        val inp = BufferedInputStream(sock.getInputStream()); val out = sock.getOutputStream()
        val req = Http.readRequest(inp) ?: return
        if (!sock.inetAddress.isSiteLocalAddress && !sock.inetAddress.isLoopbackAddress && !sock.inetAddress.isLinkLocalAddress) { Http.respond(out, 403, "text/plain", "LAN only".toByteArray()); return }
        if (req.query["k"] != key) { Http.respond(out, 403, "text/plain; charset=utf-8", "Wrong or missing key — open the exact address shown on the phone.".toByteArray()); return }
        when {
            req.method == "GET" && req.path == "/" -> Http.respond(out, 200, "text/html; charset=utf-8", Http.page(key).toByteArray())
            req.method == "POST" && req.path == "/upload" -> {
                val name = Http.safeFileName(req.query["name"] ?: "")
                val len = req.headers["content-length"]?.toLongOrNull() ?: -1
                if (name == null) { Http.respond(out, 415, "text/plain", "unsupported file".toByteArray()); return }
                if (len < 0 || len > MAX) { Http.respond(out, 413, "text/plain", "too large".toByteArray()); return }
                var f = File(inbox, name); var n = 1
                while (f.exists()) { f = File(inbox, name.substringBeforeLast('.') + " ($n)." + name.substringAfterLast('.')); n++ }
                val tmp = File(f.path + ".part")
                tmp.outputStream().use { o -> Http.copyN(inp, o, len) }
                if (tmp.length() != len) { tmp.delete(); Http.respond(out, 400, "text/plain", "incomplete".toByteArray()); return }
                tmp.renameTo(f)
                received = received + f.name; onChange?.invoke()
                runCatching { onReceived(f) }
                Http.respond(out, 200, "application/json", "{\"ok\":true}".toByteArray())
            }
            else -> Http.respond(out, 404, "text/plain", "not found".toByteArray())
        }
    }

    companion object {
        const val MAX = 1L shl 31 // 2 GiB
        /** The phone's Wi-Fi (site-local IPv4) address, or null when not on a LAN. */
        fun lanAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}

/** Minimal HTTP/1.1 helpers (pure, unit-tested). */
object Http {
    data class Request(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>)

    fun randomKey(): String { val a = "abcdefghjkmnpqrstuvwxyz23456789"; val r = SecureRandom(); return (1..6).map { a[r.nextInt(a.length)] }.joinToString("") }

    private fun readLine(inp: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = inp.read(); if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar()); if (sb.length > 8192) return null
        }
    }

    fun readRequest(inp: InputStream): Request? {
        val first = readLine(inp) ?: return null
        val parts = first.split(' '); if (parts.size < 2) return null
        val headers = HashMap<String, String>()
        while (true) { val l = readLine(inp) ?: break; if (l.isEmpty()) break; val i = l.indexOf(':'); if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim(); if (headers.size > 100) return null }
        val target = parts[1]
        return Request(parts[0].uppercase(), target.substringBefore('?'), parseQuery(target.substringAfter('?', "")), headers)
    }

    fun parseQuery(q: String): Map<String, String> = q.split('&').filter { it.isNotEmpty() }.associate {
        val k = it.substringBefore('='); val v = it.substringAfter('=', "")
        runCatching { URLDecoder.decode(k, "UTF-8") }.getOrDefault(k) to runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
    }

    /** Keeps only the last path segment, drops control/reserved characters, requires a book extension Sutoor knows. */
    fun safeFileName(raw: String): String? {
        val n = raw.replace('\\', '/').substringAfterLast('/').replace(Regex("[\\u0000-\\u001f:*?\"<>|]"), "").trim().trimStart('.')
        if (n.isEmpty() || n.length > 200) return null
        val lower = n.lowercase()
        val ok = BookFormat.of(n) != null || lower.endsWith(".zip") || lower.endsWith(".7z") || lower.endsWith(".${Backup.EXT}")
        return if (ok) n else null
    }

    fun copyN(inp: InputStream, out: OutputStream, n: Long) {
        val buf = ByteArray(64 * 1024); var left = n
        while (left > 0) { val r = inp.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (r < 0) break; out.write(buf, 0, r); left -= r }
    }

    fun respond(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val reason = mapOf(200 to "OK", 400 to "Bad Request", 403 to "Forbidden", 404 to "Not Found", 413 to "Payload Too Large", 415 to "Unsupported Media Type")[code] ?: "OK"
        out.write("HTTP/1.1 $code $reason\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body); out.flush()
    }

    /** The upload page: bilingual (Arabic first, RTL), drag & drop or picker, per-file progress, no external assets. */
    fun page(key: String): String = """<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>سطور — إرسال الكتب</title><style>
body{font-family:system-ui,"Noto Naskh Arabic",Tahoma,sans-serif;background:#0f2e28;color:#f4efe6;margin:0;display:flex;min-height:100vh;align-items:center;justify-content:center}
main{width:min(640px,92vw)}h1{font-size:28px;margin:0 0 4px}p{opacity:.8;margin:0 0 18px}
#drop{border:2px dashed #e9c46a;border-radius:22px;padding:48px 20px;text-align:center;background:rgba(255,255,255,.06);cursor:pointer;transition:.2s}
#drop.on{background:rgba(233,196,106,.18)}#drop b{font-size:20px;display:block;margin-bottom:6px}
ul{list-style:none;padding:0;margin:18px 0}li{background:rgba(255,255,255,.07);border-radius:14px;padding:10px 14px;margin:8px 0;display:flex;justify-content:space-between;gap:12px}
.ok{color:#8bd5a0}.err{color:#ff9a8a}small{opacity:.6}
</style></head><body><main><h1>📚 سطور</h1><p>اسحب الكتب إلى هنا لإرسالها إلى هاتفك — <span dir="ltr">Drop books here to send them to your phone</span></p>
<div id="drop"><b>اسحب وأفلت الملفات أو اضغط للاختيار</b><small dir="ltr">EPUB · PDF · MOBI · AZW3 · FB2 · DOCX · RTF · DOC · CBZ · CBR · CB7 · TXT · ZIP</small></div>
<input id="f" type="file" multiple hidden><ul id="l"></ul><p><small>يبقى كل شيء داخل شبكتك المحلية، بلا سحابة. Everything stays on your local network.</small></p></main>
<script>
const K=${'"'}$key${'"'},d=document.getElementById('drop'),f=document.getElementById('f'),l=document.getElementById('l');
d.onclick=()=>f.click();f.onchange=()=>send([...f.files]);
['dragenter','dragover'].forEach(e=>d.addEventListener(e,x=>{x.preventDefault();d.classList.add('on')}));
['dragleave','drop'].forEach(e=>d.addEventListener(e,x=>{x.preventDefault();d.classList.remove('on')}));
d.addEventListener('drop',x=>send([...x.dataTransfer.files]));
async function send(fs){for(const file of fs){const li=document.createElement('li');const s=document.createElement('span');s.textContent='…';li.append(document.createTextNode(file.name),s);l.prepend(li);
await new Promise(r=>{const x=new XMLHttpRequest();x.open('POST','/upload?k='+K+'&name='+encodeURIComponent(file.name));
x.upload.onprogress=e=>{if(e.lengthComputable)s.textContent=Math.round(e.loaded*100/e.total)+'%'};
x.onload=()=>{s.textContent=x.status==200?'✓':'✗ '+x.responseText;s.className=x.status==200?'ok':'err';r()};x.onerror=()=>{s.textContent='✗';s.className='err';r()};x.send(file)})}}
</script></body></html>"""
}
