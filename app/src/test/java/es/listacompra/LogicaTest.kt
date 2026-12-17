package es.listacompra

import es.listacompra.datos.Alias
import es.listacompra.datos.Articulo
import es.listacompra.datos.Compra
import es.listacompra.datos.Expresion
import es.listacompra.datos.Linea
import es.listacompra.datos.Producto
import es.listacompra.logica.Periodo
import es.listacompra.logica.aliasPara
import es.listacompra.logica.clave
import es.listacompra.logica.emparejarConLista
import es.listacompra.logica.leerTicketEnElMovil
import es.listacompra.logica.normalizar
import es.listacompra.logica.proponer
import es.listacompra.logica.resumir
import es.listacompra.logica.separarCantidad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogicaTest {
    private val leche = Producto(id = "p-leche", nombre = "Leche", preferido = null)
    private val platano = Producto(id = "p-platano", nombre = "Plátano")
    private val productos = listOf(leche, platano)
    private val laMia = Expresion(texto = "leche de la mia", productoId = "p-leche", detalle = "sin lactosa")

    @Test fun normaliza_tildes_y_signos() {
        assertEquals("leche de la mia", normalizar("Leche de la MÍA!"))
        assertEquals(clave("Plátanos"), clave("platano"))
        assertEquals(clave("melocotones"), clave("melocoton"))
    }

    @Test fun separa_la_cantidad_escrita() {
        assertEquals(Triple("leche", 6.0, null), separarCantidad("6 leche"))
        assertEquals(Triple("naranjas", 2.0, "kg"), separarCantidad("2 kg naranjas"))
        assertEquals(Triple("leche", 6.0, null), separarCantidad("leche x6"))
        assertEquals(Triple("tomates", 3.0, null), separarCantidad("tomates (3)"))
        assertEquals(Triple("pan", null, null), separarCantidad("pan"))
    }

    @Test fun la_expresion_propia_gana() {
        val p = proponer("leche de la mía", listOf(laMia), productos)
        assertEquals("p-leche", p.productoId)
        assertEquals("sin lactosa", p.detalle)
        assertNull(p.cantidad)
        val q = proponer("6 leche de la mia", listOf(laMia), productos)
        assertEquals(6.0, q.cantidad!!, 0.0)
        assertEquals("sin lactosa", q.detalle)
    }

    @Test fun sin_expresion_usa_el_producto_por_nombre_o_uno_nuevo() {
        assertEquals("p-platano", proponer("platanos", emptyList(), productos).productoId)
        val nuevo = proponer("papel higiénico", emptyList(), productos)
        assertNull(nuevo.productoId)
        assertEquals("Papel higiénico", nuevo.nombre)
        // lo que dice la IA manda en el nombre y la cantidad
        val ia = proponer("lexe", emptyList(), productos, nombreIA = "Leche", cantidadIA = 2.0)
        assertEquals("p-leche", ia.productoId)
        assertEquals(2.0, ia.cantidad!!, 0.0)
    }

    @Test fun lo_aprendido_de_los_tickets_por_cadena() {
        val eroski = Alias(cadena = "Eroski", texto = "LCH S/LACT SEMI", productoId = "p-leche", concreto = "Leche sin lactosa", actualizado = 1)
        val otra = Alias(cadena = "Mercadona", texto = "LCH S/LACT SEMI", productoId = "p-platano", actualizado = 5)
        assertEquals("p-leche", aliasPara("EROSKI", "lch s/lact semi", listOf(eroski, otra))!!.productoId)
        assertEquals("p-platano", aliasPara("Lidl", "LCH S/LACT SEMI", listOf(eroski, otra))!!.productoId)
        assertNull(aliasPara("Eroski", "PAN", listOf(eroski)))
    }

    @Test fun el_ticket_marca_lo_de_la_lista() {
        val a1 = Articulo(id = "a1", listaId = "l", texto = "leche de la mía", productoId = "p-leche")
        val a2 = Articulo(id = "a2", listaId = "l", texto = "plátanos")  // sin producto: por el nombre
        val a3 = Articulo(id = "a3", listaId = "l", texto = "pan", productoId = "p-pan")
        val l1 = Linea(id = "x1", ticketId = "t", texto = "LCH", productoId = "p-leche", importe = 6.9)
        val l2 = Linea(id = "x2", ticketId = "t", texto = "PLATANO", productoId = "p-platano", importe = 1.83)
        val l3 = Linea(id = "x3", ticketId = "t", texto = "LCH OTRA", productoId = "p-leche", importe = 1.0)
        val r = emparejarConLista(listOf(l1, l2, l3), listOf(a1, a2, a3), productos)
        assertEquals(mapOf("x1" to "a1", "x2" to "a2"), r)
    }

    @Test fun lee_un_ticket_en_el_movil() {
        val t = leerTicketEnElMovil("""
            EROSKI
            C/ Mayor 1
            16/12/2026 10:42
            LCH S/LACT SEMI 1L  6 x 1,15   6,90
            PLATANO CANARIAS
            0,734 kg x 2,49 EUR/kg   1,83
            PAN MOLDE 460G   2,35
            DTO 2A UD 50%   -0,60
            BOLSA PAPEL   0,15
            TOTAL   10,63
            TARJETA   10,63
        """.trimIndent())
        assertEquals("Eroski", t.cadena)
        assertEquals("2026-12-16", t.fecha)
        assertEquals("10:42", t.hora)
        assertEquals(10.63, t.total!!, 0.001)
        assertEquals(4, t.lineas.size)
        assertEquals(6.0, t.lineas[0].cantidad, 0.0)
        assertEquals(1.15, t.lineas[0].precioUnitario!!, 0.001)
        assertEquals("PLATANO CANARIAS", t.lineas[1].texto)
        assertEquals("kg", t.lineas[1].unidad)
        assertEquals(0.734, t.lineas[1].cantidad, 0.0001)
        assertEquals(0.60, t.lineas[2].descuento, 0.001)
        assertTrue(t.cuadra)
    }

    @Test fun estadisticas_por_tienda_dia_y_producto() {
        fun c(id: String, ticket: String, fecha: String, tienda: String, producto: String?, importe: Double, dto: Double = 0.0) =
            Compra(id, ticket, producto, "x", null, 1.0, "ud", null, importe, dto, fecha, tienda, tienda)
        val compras = listOf(
            c("1", "t1", "2026-12-14", "Eroski", "p-leche", 6.9),
            c("2", "t1", "2026-12-14", "Eroski", "p-platano", 1.83),
            c("3", "t2", "2026-12-16", "Lidl", "p-leche", 5.0, 0.5),
            c("4", "t3", "2026-12-01", "Lidl", "p-leche", 4.0),
        )
        val hoy = LocalDate.parse("2026-12-16")
        val semana = resumir(compras, mapOf("p-leche" to "Leche", "p-platano" to "Plátano"), Periodo.SEMANA, hoy)
        assertEquals(6.9 + 1.83 + 4.5, semana.total, 0.001)  // del lunes 14 al domingo 20
        assertEquals(2, semana.tickets)
        assertEquals("Eroski", semana.porTienda[0].nombre)
        assertEquals("Leche", semana.porProducto[0].nombre)
        assertEquals(11.4, semana.porProducto[0].total, 0.001)
        assertEquals("2026-12-16", semana.porDia[0].nombre)
        val mes = resumir(compras, emptyMap(), Periodo.MES, hoy)
        assertEquals(listOf("2026-S51 (14/12)", "2026-S49 (30/11)"), mes.porSemana.map { it.nombre })
    }
}
