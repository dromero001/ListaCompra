package es.listacompra.logica

import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** No se pudo leer la foto con IA (ni con el servidor ni con la clave propia). */
class SinIA(mensaje: String) : IOException(mensaje)

/**
 * Quién lee la foto: el servidor de casa si este móvil está emparejado; si no hay servidor o falla, la IA directa
 * con la clave del usuario (Ajustes → Inteligencia artificial). Si nada funciona, [SinIA] con todos los motivos
 * (y, para los tickets, quien llama la lee en el móvil sin internet).
 */
suspend fun <T> leerConRespaldo(emparejado: Boolean, configurado: Boolean,
                                porServidor: suspend () -> T, directa: suspend () -> T): T {
    val fallos = mutableListOf<String>()
    if (emparejado) {
        try { return porServidor() } catch (e: CancellationException) { throw e } catch (e: Exception) { fallos.add("servidor: ${e.message}") }
    }
    if (configurado) {
        try { return directa() } catch (e: CancellationException) { throw e } catch (e: Exception) { fallos.add("IA: ${e.message}") }
    }
    throw SinIA(if (fallos.isEmpty())
        "Para leer fotos, empareja el móvil con el servidor de casa o pon tu clave de Gemini en Ajustes → Inteligencia artificial"
    else fallos.joinToString(" · "))
}
