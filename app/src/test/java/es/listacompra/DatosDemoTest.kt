package es.listacompra

import es.listacompra.logica.clave
import es.listacompra.logica.separarCantidad
import org.junit.Assert.assertEquals
import org.junit.Test

class DatosDemoTest {

    /** Las capturas públicas salen de estos datos: lo escrito en la lista tiene que cuadrar con lo apuntado. */
    @Test fun la_cantidad_escrita_en_la_lista_demo_cuadra_con_el_articulo() {
        for (a in DatosDemo.LISTA) {
            val (resto, cantidad, unidad) = separarCantidad(a.texto)
            if (cantidad == null) continue
            assertEquals(a.texto, cantidad, a.cantidad)
            assertEquals(a.texto, unidad, a.unidad)
            assertEquals(a.texto, clave(resto), clave(a.producto))
        }
    }
}
