package es.listacompra.logica

import java.text.Normalizer
import java.util.Locale

/** «Leche de la MÍA!» → «leche de la mia». */
fun normalizar(texto: String?): String {
    val sinTildes = Normalizer.normalize(texto ?: "", Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    return sinTildes.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9ñ]+"), " ").trim()
}

/** «Plátanos» y «platano» valen igual: se quita la tilde y el plural sencillo de cada palabra. */
fun clave(texto: String?): String = normalizar(texto).split(" ").filter { it.isNotEmpty() }.joinToString(" ") { p ->
    when {
        p.length > 4 && p.endsWith("es") && p[p.length - 3] !in "aeiou" -> p.dropLast(2)
        p.length > 3 && p.endsWith("s") -> p.dropLast(1)
        else -> p
    }
}

fun euros(importe: Double?): String =
    if (importe == null) "—" else String.format(Locale("es", "ES"), "%.2f €", importe)

fun numero(n: Double): String =
    if (n == Math.floor(n) && n < 1e6) n.toLong().toString()
    else String.format(Locale("es", "ES"), "%.3f", n).trimEnd('0').trimEnd(',')

/** «6», «0,734 kg», «2 docena». */
fun cantidadTexto(cantidad: Double?, unidad: String?): String {
    if (cantidad == null) return ""
    return if (unidad.isNullOrBlank() || unidad == "ud") numero(cantidad) else "${numero(cantidad)} $unidad"
}

/** Primera letra en mayúscula («leche» → «Leche»). */
fun capitalizar(texto: String): String =
    texto.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString() }
