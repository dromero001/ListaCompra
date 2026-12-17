package es.listacompra.logica

import es.listacompra.datos.Alias
import es.listacompra.datos.Articulo
import es.listacompra.datos.Expresion
import es.listacompra.datos.Linea
import es.listacompra.datos.Producto

/** Lo que se va a apuntar en la lista a partir de un texto («leche de la mía», «6 leche», «2 kg naranjas»). */
data class Propuesta(
    val texto: String,
    val nombre: String,
    val productoId: String? = null,
    val detalle: String? = null,
    val cantidad: Double? = null,
    val unidad: String? = null,
)

/** La expresión propia que más texto cubre dentro de `texto` (palabras enteras), o null. */
fun expresionPara(texto: String, expresiones: List<Expresion>): Expresion? {
    val t = " ${normalizar(texto)} "
    return expresiones.filter { !it.borrado && it.texto.isNotBlank() && t.contains(" ${normalizar(it.texto)} ") }
        .maxByOrNull { it.texto.length }
}

/** El producto con ese nombre (sin tildes ni plural), o null. */
fun productoPorNombre(nombre: String?, productos: List<Producto>): Producto? {
    val k = clave(nombre)
    if (k.isEmpty()) return null
    return productos.firstOrNull { !it.borrado && clave(it.nombre) == k }
}

private val CANTIDAD_DELANTE = Regex("^(\\d+(?:[.,]\\d+)?)\\s*(kg|g|gr|l|litros?|ml|ud|uds|unidades|paq(?:uetes?)?|docenas?|bricks?|botes?|latas?|botellas?|bolsas?|cajas?)?\\.?\\s+(.+)$")
private val CANTIDAD_DETRAS = Regex("^(.+?)\\s*(?:x\\s*|\\(\\s*)(\\d+(?:[.,]\\d+)?)\\s*\\)?$")

private fun unidadNormal(u: String?): String? = when {
    u == null -> null
    u.startsWith("kg") -> "kg"
    u == "g" || u == "gr" -> "g"
    u.startsWith("l") && !u.startsWith("lat") -> "l"
    u == "ml" -> "ml"
    u.startsWith("ud") || u.startsWith("unidad") -> "ud"
    u.startsWith("paq") -> "paquete"
    u.startsWith("docena") -> "docena"
    u.startsWith("brick") -> "brick"
    u.startsWith("bote") -> "bote"
    u.startsWith("lata") -> "lata"
    u.startsWith("botella") -> "botella"
    u.startsWith("bolsa") -> "bolsa"
    u.startsWith("caja") -> "caja"
    else -> null
}

/** Separa la cantidad escrita a mano: «6 leche», «leche x6», «leche (6)», «2 kg naranjas». */
fun separarCantidad(texto: String): Triple<String, Double?, String?> {
    val limpio = texto.trim()
    CANTIDAD_DELANTE.find(limpio.lowercase())?.let { m ->
        val resto = limpio.substring(limpio.length - m.groupValues[3].length)
        return Triple(resto.trim(), m.groupValues[1].replace(',', '.').toDouble(), unidadNormal(m.groupValues[2].ifEmpty { null }))
    }
    CANTIDAD_DETRAS.find(limpio.lowercase())?.let { m ->
        return Triple(limpio.substring(0, m.groupValues[1].length).trim(), m.groupValues[2].replace(',', '.').toDouble(), null)
    }
    return Triple(limpio, null, null)
}

/**
 * Lo que se apunta a partir de un texto escrito a mano en la app. Primero las expresiones propias («leche de la mía»
 * → Leche, sin lactosa); si no, un producto con ese nombre; si no, un producto nuevo con ese nombre.
 */
fun proponer(texto: String, expresiones: List<Expresion>, productos: List<Producto>,
             nombreIA: String? = null, cantidadIA: Double? = null, unidadIA: String? = null,
             notaIA: String? = null): Propuesta {
    val (sinCantidad, cantidad, unidad) = separarCantidad(texto)
    val porId = productos.associateBy { it.id }
    expresionPara(texto, expresiones)?.let { e ->
        val p = porId[e.productoId]
        if (p != null) return Propuesta(texto, p.nombre, p.id, e.detalle ?: p.preferido, cantidadIA ?: cantidad, unidadIA ?: unidad)
    }
    val nombre = capitalizar(nombreIA?.takeIf { it.isNotBlank() } ?: sinCantidad)
    val producto = productoPorNombre(nombre, productos) ?: productoPorNombre(sinCantidad, productos)
    return Propuesta(texto, producto?.nombre ?: nombre, producto?.id, notaIA ?: producto?.preferido,
        cantidadIA ?: cantidad, unidadIA ?: unidad)
}

/** Lo aprendido de los tickets para ese texto: primero en la misma cadena, si no en cualquiera. */
fun aliasPara(cadena: String?, textoTicket: String, alias: List<Alias>): Alias? {
    val t = normalizar(textoTicket)
    val c = normalizar(cadena)
    val vivos = alias.filter { !it.borrado && normalizar(it.texto) == t }
    return vivos.filter { normalizar(it.cadena) == c }.maxByOrNull { it.actualizado } ?: vivos.maxByOrNull { it.actualizado }
}

/**
 * Qué artículo de la lista cubre cada línea del ticket: el mismo producto, o un artículo sin producto cuyo texto sea el
 * nombre del producto. Cada artículo se usa una vez; primero los que aún no están comprados.
 */
fun emparejarConLista(lineas: List<Linea>, articulos: List<Articulo>, productos: List<Producto>): Map<String, String> {
    val nombres = productos.associate { it.id to clave(it.nombre) }
    val libres = articulos.filter { !it.borrado }.sortedBy { if (it.comprado) 1 else 0 }.toMutableList()
    val salida = mutableMapOf<String, String>()
    for (linea in lineas) {
        val pid = linea.productoId ?: continue
        val articulo = libres.firstOrNull { it.productoId == pid }
            ?: libres.firstOrNull { it.productoId == null && clave(it.texto) == nombres[pid] }
            ?: continue
        salida[linea.id] = articulo.id
        libres.remove(articulo)
    }
    return salida
}
