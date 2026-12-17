package es.listacompra.datos

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONObject
import java.util.UUID

/*
 * Todo lo que se sincroniza con el servidor lleva:
 *  - id: UUID (se crea en el móvil, así dos móviles no chocan)
 *  - actualizado: milisegundos del último cambio (gana el más reciente)
 *  - borrado: se marca en vez de borrar, para que el borrado llegue a los demás móviles
 *  - pendiente: hay que subirlo al servidor
 */

fun nuevoId(): String = UUID.randomUUID().toString()
fun ahora(): Long = System.currentTimeMillis()

/** Tienda («Supermercado del barrio», cadena «Supermercado»). */
@Entity(tableName = "tienda")
data class Tienda(
    @PrimaryKey val id: String = nuevoId(),
    val nombre: String,
    val cadena: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Producto genérico («Leche»), con la variante preferida de la familia («sin lactosa»). */
@Entity(tableName = "producto")
data class Producto(
    @PrimaryKey val id: String = nuevoId(),
    val nombre: String,
    val preferido: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Expresión propia de la familia: «leche de la mía» → Leche, «sin lactosa». `texto` va normalizado. */
@Entity(tableName = "expresion")
data class Expresion(
    @PrimaryKey val id: String = nuevoId(),
    val texto: String,
    val productoId: String,
    val detalle: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Una lista de la compra (normalmente una por semana). */
@Entity(tableName = "lista")
data class Lista(
    @PrimaryKey val id: String = nuevoId(),
    val nombre: String,
    val creada: Long = ahora(),
    val cerrada: Boolean = false,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Lo que hay que comprar. La cantidad es opcional; `cogido` es lo que ya va en el carro. */
@Entity(tableName = "articulo", indices = [Index("listaId")])
data class Articulo(
    @PrimaryKey val id: String = nuevoId(),
    val listaId: String,
    val texto: String,
    val productoId: String? = null,
    val detalle: String? = null,
    val cantidad: Double? = null,
    val unidad: String? = null,
    val cogido: Double = 0.0,
    val comprado: Boolean = false,
    val tiendaId: String? = null,
    val marcadoEn: Long? = null,
    val orden: Int = 0,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Ticket de compra. La foto se queda en el móvil que la hizo (`foto` no se sincroniza). */
@Entity(tableName = "ticket")
data class Ticket(
    @PrimaryKey val id: String = nuevoId(),
    val tiendaId: String,
    val fecha: String,
    val hora: String? = null,
    val total: Double? = null,
    val listaId: String? = null,
    val leidoCon: String = "ia",
    val foto: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

/** Línea de un ticket. El precio pagado es importe − descuento. */
@Entity(tableName = "linea", indices = [Index("ticketId"), Index("productoId")])
data class Linea(
    @PrimaryKey val id: String = nuevoId(),
    val ticketId: String,
    val texto: String,
    val productoId: String? = null,
    val concreto: String? = null,
    val cantidad: Double = 1.0,
    val unidad: String = "ud",
    val precioUnitario: Double? = null,
    val importe: Double,
    val descuento: Double = 0.0,
    val articuloId: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
) {
    val pagado: Double get() = importe - descuento
}

/** Lo aprendido de los tickets: en la cadena X, «LCH S/LACT SEMI» es Leche («Leche sin lactosa semidesnatada 1 L»). */
@Entity(tableName = "alias")
data class Alias(
    @PrimaryKey val id: String = nuevoId(),
    val cadena: String,
    val texto: String,
    val productoId: String,
    val concreto: String? = null,
    val actualizado: Long = ahora(),
    val borrado: Boolean = false,
    val pendiente: Boolean = true,
)

// ---------- JSON para la sincronización (los campos de control van aparte) ----------

private fun JSONObject.textoONulo(clave: String): String? =
    if (has(clave) && !isNull(clave)) getString(clave).takeIf { it.isNotEmpty() } else null

private fun JSONObject.doubleONulo(clave: String): Double? =
    if (has(clave) && !isNull(clave)) getDouble(clave) else null

object Json {
    fun de(t: Tienda) = JSONObject().put("nombre", t.nombre).put("cadena", t.cadena)
    fun de(p: Producto) = JSONObject().put("nombre", p.nombre).put("preferido", p.preferido)
    fun de(e: Expresion) = JSONObject().put("texto", e.texto).put("productoId", e.productoId).put("detalle", e.detalle)
    fun de(l: Lista) = JSONObject().put("nombre", l.nombre).put("creada", l.creada).put("cerrada", l.cerrada)
    fun de(a: Articulo) = JSONObject().put("listaId", a.listaId).put("texto", a.texto).put("productoId", a.productoId)
        .put("detalle", a.detalle).put("cantidad", a.cantidad).put("unidad", a.unidad).put("cogido", a.cogido)
        .put("comprado", a.comprado).put("tiendaId", a.tiendaId).put("marcadoEn", a.marcadoEn).put("orden", a.orden)
    fun de(t: Ticket) = JSONObject().put("tiendaId", t.tiendaId).put("fecha", t.fecha).put("hora", t.hora)
        .put("total", t.total).put("listaId", t.listaId).put("leidoCon", t.leidoCon)
    fun de(l: Linea) = JSONObject().put("ticketId", l.ticketId).put("texto", l.texto).put("productoId", l.productoId)
        .put("concreto", l.concreto).put("cantidad", l.cantidad).put("unidad", l.unidad)
        .put("precioUnitario", l.precioUnitario).put("importe", l.importe).put("descuento", l.descuento)
        .put("articuloId", l.articuloId)
    fun de(a: Alias) = JSONObject().put("cadena", a.cadena).put("texto", a.texto).put("productoId", a.productoId)
        .put("concreto", a.concreto)

    fun tienda(id: String, d: JSONObject, act: Long, borrado: Boolean) =
        Tienda(id, d.optString("nombre"), d.textoONulo("cadena"), act, borrado, false)
    fun producto(id: String, d: JSONObject, act: Long, borrado: Boolean) =
        Producto(id, d.optString("nombre"), d.textoONulo("preferido"), act, borrado, false)
    fun expresion(id: String, d: JSONObject, act: Long, borrado: Boolean) =
        Expresion(id, d.optString("texto"), d.optString("productoId"), d.textoONulo("detalle"), act, borrado, false)
    fun lista(id: String, d: JSONObject, act: Long, borrado: Boolean) =
        Lista(id, d.optString("nombre"), d.optLong("creada"), d.optBoolean("cerrada"), act, borrado, false)
    fun articulo(id: String, d: JSONObject, act: Long, borrado: Boolean) = Articulo(
        id, d.optString("listaId"), d.optString("texto"), d.textoONulo("productoId"), d.textoONulo("detalle"),
        d.doubleONulo("cantidad"), d.textoONulo("unidad"), d.optDouble("cogido", 0.0), d.optBoolean("comprado"),
        d.textoONulo("tiendaId"), if (d.has("marcadoEn") && !d.isNull("marcadoEn")) d.getLong("marcadoEn") else null,
        d.optInt("orden"), act, borrado, false)
    fun ticket(id: String, d: JSONObject, act: Long, borrado: Boolean, foto: String?) = Ticket(
        id, d.optString("tiendaId"), d.optString("fecha"), d.textoONulo("hora"), d.doubleONulo("total"),
        d.textoONulo("listaId"), d.optString("leidoCon", "ia"), foto, act, borrado, false)
    fun linea(id: String, d: JSONObject, act: Long, borrado: Boolean) = Linea(
        id, d.optString("ticketId"), d.optString("texto"), d.textoONulo("productoId"), d.textoONulo("concreto"),
        d.optDouble("cantidad", 1.0), d.optString("unidad", "ud"), d.doubleONulo("precioUnitario"),
        d.optDouble("importe", 0.0), d.optDouble("descuento", 0.0), d.textoONulo("articuloId"), act, borrado, false)
    fun alias(id: String, d: JSONObject, act: Long, borrado: Boolean) =
        Alias(id, d.optString("cadena"), d.optString("texto"), d.optString("productoId"), d.textoONulo("concreto"),
            act, borrado, false)
}
