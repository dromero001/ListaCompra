package es.listacompra.logica

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class RespaldoTest {

    @Test fun si_el_servidor_lee_la_foto_no_se_usa_la_clave_propia() = runBlocking {
        var directa = 0
        val r = leerConRespaldo(emparejado = true, configurado = true,
            porServidor = { "del servidor" }, directa = { directa++; "directa" })
        assertEquals("del servidor", r)
        assertEquals(0, directa)
    }

    @Test fun si_el_servidor_falla_lee_con_la_clave_propia() = runBlocking {
        val r = leerConRespaldo(emparejado = true, configurado = true,
            porServidor = { throw IOException("sin conexión") }, directa = { "directa" })
        assertEquals("directa", r)
    }

    @Test fun sin_servidor_ni_clave_dice_donde_poner_la_clave() {
        val e = assertThrows(SinIA::class.java) {
            runBlocking { leerConRespaldo<String>(false, false, { error("no") }, { error("no") }) }
        }
        assertTrue(e.message, e.message!!.contains("Ajustes → Inteligencia artificial"))
    }

    @Test fun si_fallan_los_dos_se_dicen_los_dos_motivos() {
        val e = assertThrows(SinIA::class.java) {
            runBlocking {
                leerConRespaldo<String>(true, true, { throw IOException("servidor caído") }, { throw IOException("HTTP 429: sin cuota") })
            }
        }
        assertTrue(e.message, e.message!!.contains("servidor caído") && e.message!!.contains("HTTP 429: sin cuota"))
    }

    @Test fun si_se_cancela_no_se_intenta_con_la_clave_propia() {
        var directa = 0
        assertThrows(CancellationException::class.java) {
            runBlocking {
                leerConRespaldo(true, true, { throw CancellationException("salió de la pantalla") }, { directa++; "directa" })
            }
        }
        assertEquals(0, directa)
    }
}
