package com.projectorhome.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

/** Keeps one upload server running for the whole app. */
object Transfer {
    private var server: TransferServer? = null

    /** Called on the main thread with "pictures" or "music" after a file is added or deleted. */
    var listener: ((String) -> Unit)? = null

    fun ensureRunning(context: Context, enabled: Boolean) {
        if (enabled) {
            if (server == null) {
                val main = Handler(Looper.getMainLooper())
                val s = TransferServer(context.applicationContext) { kind -> main.post { listener?.invoke(kind) } }
                s.start()
                server = s
            }
        } else {
            server?.stop()
            server = null
        }
    }

    fun address(): String? {
        val port = server?.port ?: 0
        if (port == 0) return null
        val ip = TransferServer.localAddresses().firstOrNull() ?: return null
        return "http://$ip:$port"
    }
}

/** A tiny web server: a page to upload, view and delete pictures and music. */
class TransferServer(private val context: Context, private val onChanged: (String) -> Unit) {

    @Volatile private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    var port = 0
        private set

    fun start() {
        for (p in listOf(8080, 8081, 8888)) {
            try {
                val s = ServerSocket()
                s.reuseAddress = true
                s.bind(InetSocketAddress(p))
                serverSocket = s
                port = p
                break
            } catch (e: Exception) {
                // Port in use; try the next one.
            }
        }
        val s = serverSocket ?: return
        val thread = Thread {
            while (!s.isClosed) {
                try {
                    val client = s.accept()
                    pool.execute { handle(client) }
                } catch (e: Exception) {
                    if (s.isClosed) break
                }
            }
        }
        thread.isDaemon = true
        thread.start()
    }

    fun stop() {
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            // Already closed.
        }
        serverSocket = null
        port = 0
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 60000
            val input = BufferedInputStream(socket.getInputStream())
            val out = BufferedOutputStream(socket.getOutputStream())
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]
            val headers = HashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val i = line.indexOf(':')
                if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
            }
            val path = target.substringBefore('?')
            val query = parseQuery(target.substringAfter('?', ""))

            when {
                method == "GET" && path == "/" ->
                    send(out, 200, "text/html; charset=utf-8", TransferPage.HTML.toByteArray())
                method == "GET" && path == "/api/list" ->
                    send(out, 200, "application/json", listJson().toByteArray())
                method == "GET" && path == "/file" -> serveFile(out, query)
                method == "POST" && path == "/upload" -> upload(out, input, headers, query)
                method == "POST" && path == "/delete" -> delete(out, query)
                method == "POST" && path == "/magazines/add" -> addMagazine(out, query)
                method == "POST" && path == "/magazines/remove" -> removeMagazine(out, query)
                else -> send(out, 404, "text/plain", "Not found".toByteArray())
            }
            out.flush()
        } catch (e: Exception) {
            // Connection dropped; nothing to do.
        } finally {
            try {
                socket.close()
            } catch (e: Exception) {
                // Ignore.
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
        return sb.toString()
    }

    private fun parseQuery(q: String): Map<String, String> {
        val map = HashMap<String, String>()
        if (q.isEmpty()) return map
        for (pair in q.split("&")) {
            val i = pair.indexOf('=')
            if (i <= 0) continue
            map[pair.substring(0, i)] = URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }
        return map
    }

    /** "pictures", "music", or a games machine ("spectrum", "c16"). */
    private fun kindOf(query: Map<String, String>): String? {
        val kind = query["to"]
        return if (kind == "pictures" || kind == "music" || Retro.byId(kind) != null) kind else null
    }

    private fun dirFor(kind: String): File {
        val system = Retro.byId(kind)
        return if (system != null) Retro.folder(system) else folder(context, kind)
    }

    private fun changed(kind: String) {
        onChanged(if (Retro.byId(kind) != null) "games" else kind)
    }

    private fun listFiles(dir: File): JSONArray {
        val arr = JSONArray()
        val files = (dir.listFiles() ?: emptyArray<File>())
            .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".part") }
            .sortedByDescending { it.lastModified() }
        for (f in files) arr.put(JSONObject().put("name", f.name).put("size", f.length()))
        return arr
    }

    private fun safeName(name: String?): String? {
        if (name == null) return null
        val clean = File(name).name.trim()
        if (clean.isEmpty() || clean.startsWith(".")) return null
        return clean
    }

    private fun listJson(): String {
        val prefs = Prefs(context)
        val result = JSONObject()
        for (kind in listOf("pictures", "music")) result.put(kind, listFiles(folder(context, kind)))
        val games = JSONObject()
        for (system in Retro.ALL) {
            val arr = try {
                listFiles(Retro.folder(system))
            } catch (e: Exception) {
                JSONArray()
            }
            games.put(system.id, arr)
        }
        result.put("games", games)
        val bios = JSONArray()
        try {
            for (n in Kickstart.installed()) bios.put(n)
        } catch (e: Exception) {
            // BIOS folder not readable yet.
        }
        result.put("bios", bios)
        val mags = JSONArray()
        for (m in MagazineStore(context).all()) mags.put(m.toJson())
        result.put("magazines", mags)
        result.put("pictureSource", prefs.pictureSource)
        result.put("musicSource", prefs.musicSource)
        return result.toString()
    }

    private fun upload(out: OutputStream, input: InputStream, headers: Map<String, String>, query: Map<String, String>) {
        val kind = kindOf(query)
        val name = safeName(query["name"])
        val length = headers["content-length"]?.toLongOrNull()
        if (kind == null || name == null || length == null || length < 0) {
            send(out, 400, "text/plain", "Bad upload".toByteArray())
            return
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        val system = Retro.byId(kind)
        val allowed = when {
            kind == "music" -> Media.AUDIO_EXT
            system != null && system.id == "amiga" -> system.gameExtensions + Retro.ART_EXTENSIONS + Kickstart.EXTENSIONS
            system != null -> system.gameExtensions + Retro.ART_EXTENSIONS
            else -> Media.IMAGE_EXT
        }
        if (ext !in allowed) {
            send(out, 415, "text/plain", "That file type isn't supported".toByteArray())
            return
        }

        val dir = dirFor(kind)
        val temp = File(dir, "partial-" + System.nanoTime() + ".part")
        try {
            temp.outputStream().use { fileOut ->
                val buffer = ByteArray(64 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (n < 0) throw IOException("Upload cut short")
                    fileOut.write(buffer, 0, n)
                    remaining -= n
                }
            }
            val target = File(dir, name)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) throw IOException("Couldn't save file")
        } catch (e: IOException) {
            val message = if (system != null) {
                "The projector couldn't save the game. Check Projector Home has storage access (Launcher settings → Storage access)."
            } else {
                "The projector couldn't save the file."
            }
            send(out, 500, "text/plain; charset=utf-8", message.toByteArray())
            return
        } finally {
            if (temp.exists()) temp.delete()
        }
        // Amiga Kickstarts are recognised and moved into the BIOS folder with the right name.
        val message = if (system != null && system.id == "amiga") {
            try {
                Kickstart.handleUpload(File(dir, name))
            } catch (e: Exception) {
                "Saved, but couldn't check it: " + (e.message ?: "error")
            }
        } else {
            null
        }
        changed(kind)
        val body = JSONObject().put("ok", true).put("message", message ?: "").toString()
        send(out, 200, "application/json; charset=utf-8", body.toByteArray())
    }

    private fun delete(out: OutputStream, query: Map<String, String>) {
        val kind = kindOf(query)
        val name = safeName(query["name"])
        if (kind == null || name == null) {
            send(out, 400, "text/plain", "Bad request".toByteArray())
            return
        }
        File(dirFor(kind), name).delete()
        changed(kind)
        send(out, 200, "application/json", "{\"ok\":true}".toByteArray())
    }

    private fun addMagazine(out: OutputStream, query: Map<String, String>) {
        val id = Archive.idFromLink(query["link"] ?: "")
        if (id == null) {
            send(out, 400, "text/plain; charset=utf-8", "That doesn't look like an archive.org link".toByteArray())
            return
        }
        try {
            val magazine = Archive.lookup(id)
            MagazineStore(context).add(magazine)
            onChanged("magazines")
            val body = JSONObject().put("ok", true).put("title", magazine.title).toString()
            send(out, 200, "application/json; charset=utf-8", body.toByteArray())
        } catch (e: MagazineUnavailable) {
            send(out, 400, "text/plain; charset=utf-8", (e.message ?: "That item can't be shown").toByteArray())
        } catch (e: Exception) {
            send(out, 502, "text/plain; charset=utf-8", "The projector couldn't reach archive.org".toByteArray())
        }
    }

    private fun removeMagazine(out: OutputStream, query: Map<String, String>) {
        val id = query["id"]
        if (id.isNullOrEmpty()) {
            send(out, 400, "text/plain", "Bad request".toByteArray())
            return
        }
        MagazineStore(context).remove(id)
        onChanged("magazines")
        send(out, 200, "application/json", "{\"ok\":true}".toByteArray())
    }

    private fun serveFile(out: OutputStream, query: Map<String, String>) {
        val kind = kindOf(query)
        val name = safeName(query["name"])
        val file = if (kind != null && name != null) File(dirFor(kind), name) else null
        if (file == null || !file.isFile) {
            send(out, 404, "text/plain", "Not found".toByteArray())
            return
        }
        val type = when (file.extension.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "mp3" -> "audio/mpeg"
            else -> "application/octet-stream"
        }
        val header = "HTTP/1.1 200 OK\r\nContent-Type: " + type +
            "\r\nContent-Length: " + file.length() +
            "\r\nConnection: close\r\nCache-Control: max-age=3600\r\n\r\n"
        out.write(header.toByteArray())
        file.inputStream().use { it.copyTo(out) }
    }

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val status = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            415 -> "Unsupported Media Type"
            500 -> "Internal Server Error"
            502 -> "Bad Gateway"
            else -> "Error"
        }
        val header = "HTTP/1.1 " + code + " " + status +
            "\r\nContent-Type: " + type +
            "\r\nContent-Length: " + body.size +
            "\r\nConnection: close\r\nCache-Control: no-store\r\n\r\n"
        out.write(header.toByteArray())
        out.write(body)
    }

    companion object {
        /** Where Wi-Fi uploads are stored. The app can always read and write here. */
        fun folder(context: Context, kind: String): File {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            return File(base, if (kind == "music") "Music" else "Pictures").apply { mkdirs() }
        }

        fun localAddresses(): List<String> = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
