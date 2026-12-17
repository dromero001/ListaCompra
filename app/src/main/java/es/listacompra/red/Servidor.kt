package es.listacompra.red

import android.content.Context
import es.listacompra.logica.LineaLeida
import es.listacompra.logica.TicketLeido
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class ErrorDelServidor(mensaje: String) : IOException(mensaje)

/** Dirección del servidor de casa, token de este móvil y último número de sincronización (en las preferencias). */
class Ajustes(contexto: Context) {
    private val prefs = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    var servidor: String
        get() = prefs.getString("servidor", "") ?: ""
        set(v) = prefs.edit().putString("servidor", v.trim().trimEnd('/')).apply()
    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(v) = prefs.edit().putString("token", v).apply()
    var nombreMovil: String
        get() = prefs.getString("nombre", "") ?: ""
        set(v) = prefs.edit().putString("nombre", v).apply()
    var seq: Long
        get() = prefs.getLong("seq", 0)
        set(v) = prefs.edit().putLong("seq", v).apply()
    var ultimaSync: Long
        get() = prefs.getLong("ultima_sync", 0)
        set(v) = prefs.edit().putLong("ultima_sync", v).apply()
    var errorSync: String
        get() = prefs.getString("error_sync", "") ?: ""
        set(v) = prefs.edit().putString("error_sync", v).apply()
    var tiendaActual: String
        get() = prefs.getString("tienda_actual", "") ?: ""
        set(v) = prefs.edit().putString("tienda_actual", v).apply()
    val emparejado: Boolean get() = servidor.isNotEmpty() && token.isNotEmpty()
}

class Servidor(private val ajustes: Ajustes) {

    private fun conexion(ruta: String, plazoSeg: Int): HttpURLConnection {
        if (ajustes.servidor.isEmpty()) throw ErrorDelServidor("Este móvil aún no está emparejado con el servidor (Ajustes)")
        return (URL(ajustes.servidor + ruta).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = plazoSeg * 1000
            if (ajustes.token.isNotEmpty()) setRequestProperty("Authorization", "Bearer ${ajustes.token}")
        }
    }

    private fun leer(c: HttpURLConnection): JSONObject {
        val codigo = c.responseCode
        val cuerpo = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (codigo !in 200..299) {
            val detalle = runCatching { JSONObject(cuerpo).optString("detail") }.getOrNull().orEmpty()
            throw ErrorDelServidor(when (codigo) {
                401 -> "El servidor no reconoce este móvil: vuelve a emparejarlo (Ajustes)"
                503 -> "No se pudo leer la foto: $detalle"
                else -> "El servidor respondió $codigo ${detalle.take(200)}"
            })
        }
        return JSONObject(cuerpo)
    }

    private suspend fun postJson(ruta: String, cuerpo: JSONObject, plazoSeg: Int = 30): JSONObject = withContext(Dispatchers.IO) {
        val c = conexion(ruta, plazoSeg)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }
        leer(c)
    }

    private suspend fun postFoto(ruta: String, foto: ByteArray, campos: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val limite = "----lc" + UUID.randomUUID().toString().replace("-", "")
        val c = conexion(ruta, 120)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")
        val cuerpo = ByteArrayOutputStream()
        fun escribir(s: String) = cuerpo.write(s.toByteArray(Charsets.UTF_8))
        for ((k, v) in campos) {
            escribir("--$limite\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
        }
        escribir("--$limite\r\nContent-Disposition: form-data; name=\"foto\"; filename=\"foto.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n")
        cuerpo.write(foto)
        escribir("\r\n--$limite--\r\n")
        c.setFixedLengthStreamingMode(cuerpo.size())
        c.outputStream.use { cuerpo.writeTo(it) }
        leer(c)
    }

    suspend fun salud(): Boolean = withContext(Dispatchers.IO) {
        runCatching { leer(conexion("/api/salud", 8).apply { requestMethod = "GET" }).optBoolean("ok") }.getOrDefault(false)
    }

    /** Empareja este móvil con el contenido del QR del servidor. */
    suspend fun emparejar(qr: String, nombre: String) {
        val datos = runCatching { JSONObject(qr) }.getOrNull()
        if (datos == null || datos.optString("app") != "ListaCompra") throw ErrorDelServidor("Ese QR no es del servidor de ListaCompra")
        ajustes.servidor = datos.getString("servidor")
        ajustes.token = ""
        val r = postJson("/api/emparejar", JSONObject().put("codigo", datos.getString("codigo")).put("nombre", nombre))
        ajustes.token = r.getString("token")
        ajustes.nombreMovil = nombre
        ajustes.seq = 0
    }

    suspend fun sync(desde: Long, cambios: JSONArray): JSONObject =
        postJson("/api/sync", JSONObject().put("desde", desde).put("cambios", cambios), 60)

    /** Artículos de la foto de una lista escrita a mano: (texto, nombre, cantidad, unidad, nota). */
    suspend fun leerLista(foto: ByteArray): List<ArticuloLeido> = articulosDe(postFoto("/api/leer-lista", foto, emptyMap()))

    suspend fun leerTicket(foto: ByteArray, textoDelMovil: String?): TicketLeido = ticketDe(
        postFoto("/api/leer-ticket", foto, if (textoDelMovil.isNullOrBlank()) emptyMap() else mapOf("texto_ocr" to textoDelMovil)), "ia")
}

private fun JSONObject.txt(k: String) = if (!has(k) || isNull(k)) null else optString(k).ifEmpty { null }

/** La respuesta de la lectura de una lista (del servidor o de la IA directa): mismo JSON en los dos casos. */
fun articulosDe(r: JSONObject): List<ArticuloLeido> {
    val a = r.getJSONArray("articulos")
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        ArticuloLeido(o.getString("texto"), o.optString("nombre"),
            if (o.isNull("cantidad")) null else o.getDouble("cantidad"), o.txt("unidad"), o.txt("nota"))
    }.filter { it.texto.isNotBlank() }
}

/** La respuesta de la lectura de un ticket (del servidor o de la IA directa). */
fun ticketDe(r: JSONObject, leidoCon: String): TicketLeido {
    val t = r.getJSONObject("tienda")
    val ls = r.getJSONArray("lineas")
    return TicketLeido(
        tienda = t.optString("nombre").ifEmpty { "Tienda" }, cadena = t.txt("cadena"),
        fecha = r.txt("fecha"), hora = r.txt("hora"), total = if (!r.has("total") || r.isNull("total")) null else r.getDouble("total"),
        lineas = (0 until ls.length()).map { i ->
            val l = ls.getJSONObject(i)
            LineaLeida(l.getString("texto"), l.optDouble("cantidad", 1.0), l.optString("unidad", "ud"),
                if (!l.has("precio_unitario") || l.isNull("precio_unitario")) null else l.getDouble("precio_unitario"),
                l.optDouble("importe", 0.0), l.optDouble("descuento", 0.0), l.txt("generico"), l.txt("concreto"))
        },
        leidoCon = leidoCon)
}

data class ArticuloLeido(val texto: String, val nombre: String, val cantidad: Double?, val unidad: String?, val nota: String?)
