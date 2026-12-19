package es.listacompra

import es.listacompra.datos.Almacen
import es.listacompra.datos.Articulo
import es.listacompra.datos.Expresion
import es.listacompra.datos.Linea
import es.listacompra.datos.Lista
import es.listacompra.datos.Producto
import es.listacompra.datos.Ticket
import es.listacompra.datos.Tienda
import java.time.LocalDate

/**
 * Datos inventados para la variante «demo» (capturas del portafolio): tiendas y productos ficticios, sin datos reales
 * de nadie. Solo se cargan en la variante demo y con la base vacía.
 */
object DatosDemo {
    /** Un artículo de la lista de la semana: lo escrito, el producto, y la cantidad y unidad apuntadas. */
    data class ArticuloDemo(val texto: String, val producto: String, val cantidad: Double? = null, val unidad: String? = null)

    val LISTA = listOf(ArticuloDemo("leche de la mía", "Leche", 6.0), ArticuloDemo("pan", "Pan"),
        ArticuloDemo("2 kg manzanas", "Manzana", 2.0, "kg"), ArticuloDemo("tomates", "Tomate"), ArticuloDemo("café", "Café"),
        ArticuloDemo("yogures", "Yogur natural", 8.0), ArticuloDemo("papel higiénico", "Papel higiénico"),
        ArticuloDemo("huevos", "Huevos"))

    suspend fun sembrar(a: Almacen) {
        if (a.productosYa().isNotEmpty()) return
        val hoy = LocalDate.now()
        val tiendas = listOf(Tienda(nombre = "SuperBarrio Centro", cadena = "SuperBarrio"),
            Tienda(nombre = "Mercado Verde", cadena = "Mercado Verde"), Tienda(nombre = "Ahorra+ Avenida", cadena = "Ahorra+"))
        tiendas.forEach { a.guardar(it) }
        val nombres = listOf("Leche", "Pan", "Plátano", "Huevos", "Tomate", "Aceite de oliva", "Yogur natural", "Café",
            "Papel higiénico", "Manzana", "Pasta", "Queso")
        val p = nombres.associateWith { Producto(nombre = it) }
        p.values.forEach { a.guardar(it) }
        a.guardar(p.getValue("Leche").copy(preferido = "sin lactosa"))
        a.guardar(Expresion(texto = "leche de la mia", productoId = p.getValue("Leche").id, detalle = "sin lactosa"))

        // tickets de las últimas tres semanas
        data class L(val producto: String, val texto: String, val cantidad: Double, val unidad: String, val precio: Double, val dto: Double = 0.0)
        fun ticket(tienda: Tienda, diasAtras: Long, lineas: List<L>) = Pair(Ticket(tiendaId = tienda.id,
            fecha = hoy.minusDays(diasAtras).toString(), hora = "10:${(10 + diasAtras) % 60}", total = lineas.sumOf { it.cantidad * it.precio - it.dto }), lineas)
        val tickets = listOf(
            ticket(tiendas[0], 1, listOf(L("Leche", "LECHE S/LACT 1L", 6.0, "ud", 1.15), L("Pan", "BARRA PAN", 2.0, "ud", 0.95),
                L("Plátano", "PLATANO", 1.2, "kg", 2.29), L("Huevos", "HUEVOS M DOC", 1.0, "ud", 2.89), L("Café", "CAFE MOLIDO 250G", 1.0, "ud", 3.95, 0.6))),
            ticket(tiendas[1], 3, listOf(L("Tomate", "TOMATE RAMA", 1.5, "kg", 2.49), L("Manzana", "MANZANA GOLDEN", 2.0, "kg", 1.99),
                L("Queso", "QUESO SEMI", 1.0, "ud", 4.50))),
            ticket(tiendas[2], 8, listOf(L("Leche", "L.SEMI S/L", 6.0, "ud", 1.09), L("Aceite de oliva", "ACEITE OLIVA V.E. 1L", 1.0, "ud", 7.95),
                L("Papel higiénico", "PAPEL HIG 12R", 1.0, "ud", 4.20, 0.8), L("Pasta", "MACARRON 500G", 2.0, "ud", 0.89))),
            ticket(tiendas[0], 10, listOf(L("Yogur natural", "YOGUR NAT 8U", 1.0, "ud", 1.79), L("Pan", "BARRA PAN", 2.0, "ud", 0.95),
                L("Plátano", "PLATANO", 1.0, "kg", 2.19))),
            ticket(tiendas[1], 15, listOf(L("Leche", "LECHE SIN LACTOSA", 6.0, "ud", 1.19), L("Tomate", "TOMATE", 1.0, "kg", 2.29),
                L("Huevos", "HUEVOS L 12", 1.0, "ud", 3.10))),
        )
        for ((t, lineas) in tickets) {
            a.guardar(t)
            lineas.forEach { l ->
                a.guardar(Linea(ticketId = t.id, texto = l.texto, productoId = p.getValue(l.producto).id, cantidad = l.cantidad,
                    unidad = l.unidad, precioUnitario = l.precio, importe = l.cantidad * l.precio, descuento = l.dto))
            }
        }

        // la lista de esta semana, con parte ya en el carro
        val lista = Lista(nombre = "Compra de la semana")
        a.guardar(lista)
        LISTA.forEachIndexed { i, (texto, prod, cant, unidad) ->
            val comprado = i in setOf(1, 3, 6)
            a.guardar(Articulo(listaId = lista.id, texto = texto, productoId = p.getValue(prod).id,
                detalle = if (prod == "Leche") "sin lactosa" else null, cantidad = cant, unidad = unidad,
                cogido = if (texto == "leche de la mía") 2.0 else if (comprado) 1.0 else 0.0,
                comprado = comprado, tiendaId = if (comprado) tiendas[0].id else null, orden = i))
        }
    }
}
