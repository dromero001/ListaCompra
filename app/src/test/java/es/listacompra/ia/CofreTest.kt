package es.listacompra.ia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class CofreTest {
    /** Las preferencias del cofre, en memoria. */
    private class GuardadoFalso : Guardado {
        val datos = mutableMapOf<String, String>()
        override fun leer(nombre: String) = datos[nombre]
        override fun poner(nombre: String, valor: String) { datos[nombre] = valor }
        override fun quitar(nombre: String) { datos.remove(nombre) }
        override fun tiene(nombre: String) = nombre in datos
    }

    /** Cifra dándole la vuelta a los bytes; con `llavePerdida` falla como el almacén tras restaurar una copia. */
    private class CifradorFalso : Cifrador {
        var llavePerdida = false
        override fun cifrar(datos: ByteArray) = datos.reversedArray()
        override fun descifrar(datos: ByteArray): ByteArray {
            if (llavePerdida) throw AEADBadTagException("llave distinta")
            return datos.reversedArray()
        }
    }

    @Test fun guarda_y_lee_la_clave() {
        val cofre = Cofre(GuardadoFalso(), CifradorFalso())
        cofre.guardar(Cofre.GEMINI, " clave-de-prueba ")
        assertEquals("clave-de-prueba", cofre.leer(Cofre.GEMINI))
        assertTrue(cofre.tiene(Cofre.GEMINI))
    }

    @Test fun si_la_llave_ya_no_descifra_se_olvida_la_clave() {
        val cifrador = CifradorFalso()
        val cofre = Cofre(GuardadoFalso(), cifrador)
        cofre.guardar(Cofre.GEMINI, "clave-de-prueba")
        cifrador.llavePerdida = true
        assertNull(cofre.leer(Cofre.GEMINI))
        assertFalse(cofre.tiene(Cofre.GEMINI))
    }

    @Test fun al_arrancar_dice_que_claves_se_han_perdido() {
        val cifrador = CifradorFalso()
        val cofre = Cofre(GuardadoFalso(), cifrador)
        assertEquals(emptyList<String>(), cofre.descartarIlegibles())
        cofre.guardar(Cofre.CLAUDE, "clave-de-prueba")
        assertEquals(emptyList<String>(), cofre.descartarIlegibles())
        cifrador.llavePerdida = true
        assertEquals(listOf(Cofre.CLAUDE), cofre.descartarIlegibles())
        assertFalse(cofre.tiene(Cofre.CLAUDE))
    }
}
