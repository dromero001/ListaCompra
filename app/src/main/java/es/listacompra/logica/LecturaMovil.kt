package es.listacompra.logica

/** Ticket leído (por el servidor con IA, o en el móvil sin internet) antes de revisarlo. */
data class LineaLeida(
    val texto: String,
    val cantidad: Double = 1.0,
    val unidad: String = "ud",
    val precioUnitario: Double? = null,
    val importe: Double,
    val descuento: Double = 0.0,
    val generico: String? = null,
    val concreto: String? = null,
)

data class TicketLeido(
    val tienda: String,
    val cadena: String?,
    val fecha: String?,
    val hora: String?,
    val total: Double?,
    val lineas: List<LineaLeida>,
    val leidoCon: String,
) {
    val sumaLineas: Double get() = lineas.sumOf { it.importe - it.descuento }
    val cuadra: Boolean get() = total != null && kotlin.math.abs(sumaLineas - total) <= 0.05
}

val CADENAS = listOf("Eroski", "Mercadona", "Lidl", "BM", "Aldi", "Carrefour", "Dia", "Alcampo", "Caprabo",
    "Simply", "Hipercor", "El Corte Inglés", "Gadis", "Froiz", "Consum", "Ahorramas")

/** La cadena conocida cuyo nombre aparece en el texto («EROSKI CITY» → «Eroski»), o null. */
fun cadenaDe(nombre: String): String? = CADENAS.firstOrNull { normalizar(nombre).contains(normalizar(it)) }

/**
 * La cadena de un ticket leído: la conocida que corresponda a la que da la IA (o, si no da ninguna, al nombre de la
 * tienda); si no es ninguna conocida, la de la IA tal cual. Así los alias aprendidos son de la misma cadena.
 */
fun cadenaDelTicket(cadena: String?, tienda: String): String? = cadenaDe(cadena ?: tienda) ?: cadena

private val PRECIO_AL_FINAL = Regex("^(.*?)\\s+(-?\\d{1,4}[.,]\\d{2})\\s*(?:€|eur|e)?\\s*[a-z]?$", RegexOption.IGNORE_CASE)
private val PESO = Regex("(\\d+[.,]\\d{1,3})\\s*kg\\s*x\\s*(\\d+[.,]\\d{2})", RegexOption.IGNORE_CASE)
private val UNIDADES_POR_PRECIO = Regex("^(\\d+)\\s*x\\s*(\\d+[.,]\\d{2})", RegexOption.IGNORE_CASE)
private val NO_ES_PRODUCTO = Regex("total|subtotal|iva|base imp|tarjeta|efectivo|cambio|entregad|a pagar|importe|" +
    "visa|mastercard|cuota|n\\.?i\\.?f|cif|tel[eé]fono|factura|ticket|operaci|autoriz|contactless|puntos|saldo",
    RegexOption.IGNORE_CASE)
private val FECHA = Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})")
private val HORA = Regex("\\b(\\d{1,2}):(\\d{2})\\b")

private fun dinero(s: String) = s.replace(',', '.').toDouble()

/**
 * Lectura sencilla del texto de un ticket en el propio móvil (sin internet): líneas con un precio al final; el peso
 * («0,734 kg x 2,49») va a la línea anterior; los importes negativos son descuentos de la línea anterior.
 */
fun leerTicketEnElMovil(texto: String): TicketLeido {
    val renglones = texto.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val lineas = mutableListOf<LineaLeida>()
    var total: Double? = null
    var pendiente: String? = null  // descripción sin precio (el precio viene en la línea del peso)
    for (r in renglones) {
        val peso = PESO.find(r)
        val conPrecio = PRECIO_AL_FINAL.find(r)
        if (NO_ES_PRODUCTO.containsMatchIn(r)) {
            if (Regex("total", RegexOption.IGNORE_CASE).containsMatchIn(r) && !Regex("sub", RegexOption.IGNORE_CASE).containsMatchIn(r) && conPrecio != null && total == null) {
                total = dinero(conPrecio.groupValues[2])
            }
            pendiente = null
            continue
        }
        if (conPrecio == null) {
            pendiente = r.takeIf { peso == null && r.any { it.isLetter() } }
            continue
        }
        val importe = dinero(conPrecio.groupValues[2])
        val descripcion = conPrecio.groupValues[1].trim()
        when {
            importe < 0 && lineas.isNotEmpty() -> {
                val ultima = lineas.removeAt(lineas.size - 1)
                lineas.add(ultima.copy(descuento = ultima.descuento - importe))
            }
            peso != null -> {
                val nombre = pendiente ?: descripcion.substringBefore(peso.value).trim().ifEmpty { "Producto a peso" }
                lineas.add(LineaLeida(nombre, dinero(peso.groupValues[1]), "kg", dinero(peso.groupValues[2]), importe))
            }
            else -> {
                val porUnidades = UNIDADES_POR_PRECIO.find(descripcion.substringAfterLast("  ").trim())
                val nombre = descripcion.replace(Regex("\\s+\\d+\\s*x\\s*\\d+[.,]\\d{2}\\s*$", RegexOption.IGNORE_CASE), "").trim()
                if (nombre.any { it.isLetter() }) {
                    lineas.add(LineaLeida(nombre, porUnidades?.groupValues?.get(1)?.toDouble() ?: 1.0, "ud",
                        porUnidades?.groupValues?.get(2)?.let(::dinero), importe))
                }
            }
        }
        pendiente = null
    }
    val cadena = CADENAS.firstOrNull { c -> renglones.take(8).any { Regex("\\b${Regex.escape(c)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) } }
    val fecha = FECHA.find(texto)?.let { m ->
        val anyo = m.groupValues[3].let { if (it.length == 2) "20$it" else it }
        "%s-%02d-%02d".format(anyo, m.groupValues[2].toInt(), m.groupValues[1].toInt())
    }
    val hora = HORA.find(texto)?.let { "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
    return TicketLeido(cadena ?: renglones.firstOrNull() ?: "Tienda", cadena, fecha, hora, total, lineas, "movil")
}
