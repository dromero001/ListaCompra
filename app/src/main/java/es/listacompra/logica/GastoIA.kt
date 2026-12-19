package es.listacompra.logica

import org.json.JSONObject
import java.time.LocalDate

/**
 * Tope de gasto diario de Claude en este móvil (como el del servidor, TOPE_DIARIO_USD en servidor/lectura.py).
 * Lo gastado se guarda por día («AAAA-MM-DD» → USD); `leer` y `escribir` lo llevan a las preferencias.
 */
class GastoIA(
    private val leer: () -> Map<String, Double>,
    private val escribir: (Map<String, Double>) -> Unit,
    val tope: Double = TOPE_DIARIO_USD,
    private val hoy: () -> LocalDate = { LocalDate.now() },
) {
    fun deHoy(): Double = leer()[hoy().toString()] ?: 0.0

    fun queda(): Boolean = deHoy() < tope

    @Synchronized
    fun sumar(usd: Double) {
        val dia = hoy()
        val desde = dia.minusDays(DIAS_GUARDADOS - 1L).toString()  // «AAAA-MM-DD» se ordena como fecha
        val datos = leer().filterKeys { it >= desde }.toMutableMap()
        datos[dia.toString()] = (datos[dia.toString()] ?: 0.0) + usd
        escribir(datos)
    }

    companion object {
        const val TOPE_DIARIO_USD = 1.0
        const val DIAS_GUARDADOS = 7
    }
}

/** Precio de Claude por millón de tokens (entrada, salida), el mismo que PRECIO_POR_MILLON en servidor/lectura.py. */
const val PRECIO_ENTRADA_POR_MILLON = 2.00
const val PRECIO_SALIDA_POR_MILLON = 10.00

/** Lo que ha costado una respuesta de Claude, en USD, a partir de su `usage`. */
fun costeClaude(uso: JSONObject): Double =
    (uso.optLong("input_tokens") * PRECIO_ENTRADA_POR_MILLON + uso.optLong("output_tokens") * PRECIO_SALIDA_POR_MILLON) / 1e6
