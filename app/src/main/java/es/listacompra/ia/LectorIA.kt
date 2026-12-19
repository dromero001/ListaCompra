package es.listacompra.ia

import android.content.Context
import android.util.Base64
import es.listacompra.logica.GastoIA
import es.listacompra.logica.SinIA
import es.listacompra.logica.costeClaude
import es.listacompra.logica.TicketLeido
import es.listacompra.red.ArticuloLeido
import es.listacompra.red.articulosDe
import es.listacompra.red.ticketDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Respuesta de error de la API de IA, con lo que dice su cuerpo (nunca las cabeceras ni la clave). */
class ErrorHttp(val codigo: Int, val mensaje: String?) : IOException("HTTP $codigo" + if (mensaje == null) "" else ": $mensaje")

/** El gasto diario de Claude de este móvil, en las preferencias «gasto_ia» (día «AAAA-MM-DD» → USD). */
fun gastoEnPreferencias(contexto: Context): GastoIA {
    val prefs = contexto.getSharedPreferences("gasto_ia", Context.MODE_PRIVATE)
    return GastoIA(
        leer = { prefs.all.mapNotNull { (dia, usd) -> (usd as? String)?.toDoubleOrNull()?.let { dia to it } }.toMap() },
        escribir = { datos -> prefs.edit().clear().apply { datos.forEach { (dia, usd) -> putString(dia, usd.toString()) } }.commit() })
}

/** El `error.message` del cuerpo de un error de Gemini o de Anthropic (el mismo campo en las dos), recortado. */
fun mensajeDeError(cuerpo: String): String? =
    runCatching { JSONObject(cuerpo).optJSONObject("error")?.optString("message") }.getOrNull()
        ?.trim()?.takeIf { it.isNotEmpty() }?.take(200)

/**
 * Si tras este error de Gemini merece la pena probar con otro modelo: no si la petición o la clave están mal
 * (400, 401, 403: fallarían igual con todos); sí si falta cuota (429), no existe el modelo (404) o falla Google (5xx).
 */
fun debeProbarOtroModelo(codigo: Int): Boolean = codigo !in setOf(400, 401, 403)

/**
 * Lectura de fotos desde el propio móvil con la clave del usuario (Ajustes → Inteligencia artificial), para quien no
 * tenga servidor en casa. Mismas instrucciones y esquemas que el servidor (servidor/lectura.py): primero Gemini
 * (varios modelos, por si uno no tiene cuota) y, si falla y hay clave, Claude.
 */
class LectorIA(private val cofre: Cofre, private val gasto: GastoIA) {

    val configurado: Boolean get() = cofre.tiene(Cofre.GEMINI) || cofre.tiene(Cofre.CLAUDE)

    suspend fun leerLista(foto: ByteArray, conocidos: List<String>): List<ArticuloLeido> {
        val pregunta = PREGUNTA_LISTA.format(conConocidos(conocidos), UNIDADES.joinToString(", "))
        return articulosDe(preguntar(foto, pregunta, esquemaLista()))
    }

    suspend fun leerTicket(foto: ByteArray, conocidos: List<String>, textoDelMovil: String?): TicketLeido {
        var pregunta = PREGUNTA_TICKET.format(conConocidos(conocidos))
        if (!textoDelMovil.isNullOrBlank()) pregunta += "\nTexto que el móvil leyó del ticket (puede tener errores): " + textoDelMovil.take(6000)
        return ticketDe(preguntar(foto, pregunta, esquemaTicket()), "ia")
    }

    private suspend fun preguntar(foto: ByteArray, pregunta: String, esquema: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val errores = mutableListOf<String>()
        cofre.leer(Cofre.GEMINI)?.let { clave ->
            for (modelo in MODELOS_GEMINI) {
                try {
                    return@withContext gemini(clave, modelo, foto, pregunta, esquema)
                } catch (e: Exception) {
                    errores.add("Gemini $modelo: ${e.message}")
                    if (e is ErrorHttp && !debeProbarOtroModelo(e.codigo)) break  // clave o petición mal: no insistir
                }
            }
        }
        cofre.leer(Cofre.CLAUDE)?.let { clave ->
            try {
                return@withContext claude(clave, foto, pregunta, esquema)
            } catch (e: Exception) {
                errores.add("Claude: ${e.message}")
            }
        }
        throw SinIA(if (errores.isEmpty()) "No hay ninguna clave de IA en Ajustes" else errores.joinToString(" · "))
    }

    private fun post(url: String, cabeceras: Map<String, String>, cuerpo: JSONObject): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15000; readTimeout = 120000
            setRequestProperty("Content-Type", "application/json")
            cabeceras.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        c.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }
        val codigo = c.responseCode
        val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (codigo !in 200..299) throw ErrorHttp(codigo, mensajeDeError(texto))
        return JSONObject(texto)
    }

    private fun gemini(clave: String, modelo: String, foto: ByteArray, pregunta: String, esquema: JSONObject): JSONObject {
        val cuerpo = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg")
                    .put("data", Base64.encodeToString(foto, Base64.NO_WRAP))))
                .put(JSONObject().put("text", pregunta)))))
            .put("generationConfig", JSONObject().put("temperature", 0).put("responseMimeType", "application/json")
                .put("responseSchema", paraGemini(esquema)))
        val r = post("https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent",
            mapOf("x-goog-api-key" to clave), cuerpo)
        val texto = r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            .getJSONObject(0).getString("text")
        return JSONObject(texto)
    }

    private fun claude(clave: String, foto: ByteArray, pregunta: String, esquema: JSONObject): JSONObject {
        if (!gasto.queda()) throw IOException("tope diario de 1 $ de Claude alcanzado")
        val cuerpo = JSONObject().put("model", MODELO_CLAUDE).put("max_tokens", 8192)
            .put("output_config", JSONObject().put("effort", "low")
                .put("format", JSONObject().put("type", "json_schema").put("schema", esquema)))
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64")
                    .put("media_type", "image/jpeg").put("data", Base64.encodeToString(foto, Base64.NO_WRAP))))
                .put(JSONObject().put("type", "text").put("text", pregunta)))))
        val r = post("https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to clave, "anthropic-version" to "2023-06-01"), cuerpo)
        r.optJSONObject("usage")?.let { gasto.sumar(costeClaude(it)) }
        if (r.optString("stop_reason") == "refusal") throw IOException("no ha querido leerla")
        val bloques = r.getJSONArray("content")
        for (i in 0 until bloques.length()) {
            val b = bloques.getJSONObject(i)
            if (b.optString("type") == "text") return JSONObject(b.getString("text"))
        }
        throw IOException("respuesta sin texto")
    }

    companion object {
        val MODELOS_GEMINI = listOf("gemini-2.5-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-flash-lite-latest")
        const val MODELO_CLAUDE = "claude-sonnet-5-5"
        val UNIDADES = listOf("ud", "kg", "g", "l", "ml", "paquete", "docena", "brick", "bote", "lata", "botella", "bolsa", "caja")

        private fun conConocidos(nombres: List<String>): String {
            val n = nombres.filter { it.isNotBlank() }.distinct().sorted().take(400)
            return if (n.isEmpty()) "" else "Si es uno de estos productos que ya usa la familia, pon exactamente ese nombre: ${n.joinToString("; ")}."
        }

        // ---------- esquemas (JSON Schema, como en el servidor) ----------
        private fun tipo(t: String, nulo: Boolean = false): JSONObject =
            JSONObject().put("type", if (nulo) JSONArray().put(t).put("null") else t)

        private fun objeto(props: Map<String, JSONObject>): JSONObject = JSONObject().put("type", "object")
            .put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
            .put("required", JSONArray(props.keys.toList())).put("additionalProperties", false)

        fun esquemaLista(): JSONObject = objeto(mapOf("articulos" to JSONObject().put("type", "array").put("items", objeto(linkedMapOf(
            "texto" to tipo("string"), "nombre" to tipo("string"), "cantidad" to tipo("number", true),
            "unidad" to tipo("string", true).put("enum", JSONArray(UNIDADES).put(JSONObject.NULL)),
            "nota" to tipo("string", true))))))

        fun esquemaTicket(): JSONObject = objeto(linkedMapOf(
            "tienda" to objeto(linkedMapOf("nombre" to tipo("string"), "cadena" to tipo("string", true),
                "direccion" to tipo("string", true), "nif" to tipo("string", true))),
            "fecha" to tipo("string", true), "hora" to tipo("string", true), "total" to tipo("number", true),
            "lineas" to JSONObject().put("type", "array").put("items", objeto(linkedMapOf(
                "texto" to tipo("string"), "cantidad" to tipo("number"), "unidad" to tipo("string").put("enum", JSONArray(UNIDADES)),
                "precio_unitario" to tipo("number", true), "importe" to tipo("number"), "descuento" to tipo("number"),
                "generico" to tipo("string"), "concreto" to tipo("string"))))))

        /** JSON Schema → esquema de Gemini (tipos en mayúsculas, «nullable», sin additionalProperties). */
        fun paraGemini(e: JSONObject): JSONObject {
            val salida = JSONObject()
            var t: Any? = e.opt("type")
            if (t is JSONArray) {
                val tipos = (0 until t.length()).map { t.getString(it) }
                salida.put("nullable", "null" in tipos)
                t = tipos.first { it != "null" }
            }
            if (t is String) salida.put("type", t.uppercase())
            e.optJSONArray("enum")?.let { en ->
                val valores = JSONArray()
                for (i in 0 until en.length()) if (!en.isNull(i)) valores.put(en.get(i)) else salida.put("nullable", true)
                salida.put("enum", valores)
            }
            e.optJSONObject("properties")?.let { p ->
                val props = JSONObject()
                val orden = JSONArray()
                p.keys().forEach { k -> props.put(k, paraGemini(p.getJSONObject(k))); orden.put(k) }
                salida.put("properties", props).put("propertyOrdering", orden)
            }
            e.optJSONArray("required")?.let { salida.put("required", it) }
            e.optJSONObject("items")?.let { salida.put("items", paraGemini(it)) }
            return salida
        }

        const val PREGUNTA_LISTA = """Es la foto de una lista de la compra escrita a mano, en español, de una familia de España.
Devuelve un artículo por cada línea o cosa apuntada, en el mismo orden:
- texto: lo que pone, tal cual (respeta expresiones como «leche de la mía» o «el pan de siempre»).
- nombre: el producto genérico, corto, en español y en singular con mayúscula inicial («Leche», «Pan», «Plátano», «Papel higiénico»). %s
- cantidad: solo si está apuntada (número; «media docena» = 6 con unidad «ud», «1/2 kg» = 0.5 con «kg»). Si no, null.
- unidad: la de la cantidad si se dice (%s); si no, null.
- nota: marca, tipo o detalle que añada la línea («sin lactosa», «la de los niños»), o null.
No inventes nada que no esté escrito. Ignora lo tachado. Si una palabra no se lee, pon tu mejor lectura en texto."""

        const val PREGUNTA_TICKET = """Es la foto de un ticket de compra de un supermercado de España.
Devuelve:
- tienda: nombre comercial del establecimiento; cadena (la marca del supermercado); dirección y NIF si salen.
- fecha (AAAA-MM-DD) y hora (HH:MM) de la compra; total pagado.
- lineas: una por producto comprado, en el orden del ticket:
  - texto: la descripción tal cual sale en el ticket (con sus abreviaturas).
  - cantidad y unidad: unidades («ud») o peso («kg») si es a granel («0,734 kg x 2,49 €/kg» → 0.734 «kg»).
  - precio_unitario: precio por unidad o por kg si sale; si no, null.
  - importe: lo que suma esa línea en el ticket, antes de descuentos.
  - descuento: lo que se descuenta a ESA línea (promociones, 2.ª unidad, cupones que salen debajo), en positivo; 0 si nada.
  - generico: producto genérico corto en español y singular («Leche», «Plátano», «Pan de molde»). %s
  - concreto: el producto completo y legible, con tipo, marca y formato si se deducen
    («Leche sin lactosa semidesnatada 1 L», con la marca si sale). No inventes la marca si no se deduce.
No incluyas como líneas el total, el IVA, la forma de pago, las bolsas de cambio ni los descuentos ya repartidos
(las bolsas que se cobran sí son una línea). Si una línea no se lee bien, pon tu mejor lectura."""
    }
}
