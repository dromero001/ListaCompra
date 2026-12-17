package es.listacompra.logica

import es.listacompra.datos.Compra
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

enum class Periodo(val texto: String) {
    SEMANA("Esta semana"), SEMANA_PASADA("Semana pasada"), MES("Este mes"), TODO("Todo")
}

/** [desde, hasta] (fechas ISO, incluidas) de un periodo; null = sin límite. */
fun rango(periodo: Periodo, hoy: LocalDate = LocalDate.now()): Pair<String?, String?> {
    val lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return when (periodo) {
        Periodo.SEMANA -> lunes.toString() to lunes.plusDays(6).toString()
        Periodo.SEMANA_PASADA -> lunes.minusWeeks(1).toString() to lunes.minusDays(1).toString()
        Periodo.MES -> hoy.withDayOfMonth(1).toString() to hoy.withDayOfMonth(hoy.lengthOfMonth()).toString()
        Periodo.TODO -> null to null
    }
}

data class Fila(val nombre: String, val total: Double, val veces: Int, val cantidad: Double = 0.0, val unidad: String? = null)

data class Resumen(
    val total: Double,
    val tickets: Int,
    val porTienda: List<Fila>,
    val porDia: List<Fila>,
    val porProducto: List<Fila>,
    val porSemana: List<Fila>,
)

/** «2026-S51 (15/12)». */
fun semanaDe(fecha: String): String {
    val d = LocalDate.parse(fecha)
    val lunes = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return "%d-S%02d (%02d/%02d)".format(d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
        lunes.dayOfMonth, lunes.monthValue)
}

fun resumir(compras: List<Compra>, nombres: Map<String, String>, periodo: Periodo, hoy: LocalDate = LocalDate.now()): Resumen {
    val (desde, hasta) = rango(periodo, hoy)
    val dentro = compras.filter { c ->
        runCatching { LocalDate.parse(c.fecha) }.isSuccess && (desde == null || c.fecha >= desde) && (hasta == null || c.fecha <= hasta)
    }
    fun agrupar(clave: (Compra) -> String, ordenPorNombre: Boolean = false, conCantidad: Boolean = false): List<Fila> {
        val filas = dentro.groupBy(clave).map { (k, cs) ->
            val unidades = cs.map { it.unidad }.distinct()
            Fila(k, cs.sumOf { it.pagado }, cs.map { it.ticketId }.distinct().size,
                if (conCantidad && unidades.size == 1) cs.sumOf { it.cantidad } else 0.0,
                if (conCantidad && unidades.size == 1) unidades[0] else null)
        }
        return if (ordenPorNombre) filas.sortedByDescending { it.nombre } else filas.sortedByDescending { it.total }
    }
    return Resumen(
        total = dentro.sumOf { it.pagado },
        tickets = dentro.map { it.ticketId }.distinct().size,
        porTienda = agrupar({ it.tiendaNombre }),
        porDia = agrupar({ it.fecha }, ordenPorNombre = true),
        porProducto = agrupar({ c -> c.productoId?.let { nombres[it] } ?: c.concreto ?: c.texto }, conCantidad = true),
        porSemana = agrupar({ semanaDe(it.fecha) }, ordenPorNombre = true),
    )
}
