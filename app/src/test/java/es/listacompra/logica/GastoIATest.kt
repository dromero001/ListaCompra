package es.listacompra.logica

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GastoIATest {
    private var guardado: Map<String, Double> = emptyMap()
    private var dia = LocalDate.of(2026, 12, 19)
    private val gasto = GastoIA(leer = { guardado }, escribir = { guardado = it }, hoy = { dia })

    @Test fun sin_gasto_queda_presupuesto() {
        assertTrue(gasto.queda())
    }

    @Test fun gastado_el_tope_no_queda() {
        gasto.sumar(0.4)
        assertTrue(gasto.queda())
        gasto.sumar(0.6)
        assertFalse(gasto.queda())
    }

    @Test fun al_dia_siguiente_vuelve_a_quedar() {
        gasto.sumar(1.0)
        dia = dia.plusDays(1)
        assertTrue(gasto.queda())
    }

    @Test fun solo_se_guardan_los_ultimos_7_dias() {
        repeat(10) { gasto.sumar(0.01); dia = dia.plusDays(1) }
        gasto.sumar(0.01)
        assertEquals((4..10).map { LocalDate.of(2026, 12, 19).plusDays(it.toLong()).toString() }.toSet(), guardado.keys)
    }

    @Test fun el_coste_de_claude_es_el_mismo_que_calcula_el_servidor() {
        // servidor/lectura.py: (input_tokens * 2.00 + output_tokens * 10.00) / 1e6
        assertEquals(0.014, costeClaude(JSONObject("""{"input_tokens": 2000, "output_tokens": 1000}""")), 1e-12)
    }
}
