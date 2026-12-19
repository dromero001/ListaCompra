package es.listacompra.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadenaTest {

    @Test fun la_cadena_que_da_la_ia_se_lleva_a_la_conocida() {
        assertEquals("Eroski", cadenaDelTicket("EROSKI CITY", "Eroski City Plaza"))
    }

    @Test fun una_cadena_desconocida_se_queda_como_viene() {
        assertEquals("SuperBarrio", cadenaDelTicket("SuperBarrio", "SuperBarrio Centro"))
    }

    @Test fun sin_cadena_se_saca_del_nombre_de_la_tienda() {
        assertEquals("Mercadona", cadenaDelTicket(null, "MERCADONA S.A."))
        assertNull(cadenaDelTicket(null, "Frutería Ejemplo"))
    }
}
