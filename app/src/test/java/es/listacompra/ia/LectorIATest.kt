package es.listacompra.ia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

class LectorIATest {

    @Test fun el_mensaje_de_error_sale_del_cuerpo_json() {
        assertEquals("API key not valid", mensajeDeError("""{"error":{"message":"API key not valid"}}"""))
    }

    @Test fun el_mensaje_de_error_se_recorta_y_sin_json_no_hay() {
        assertEquals(200, mensajeDeError("""{"error":{"message":"${"x".repeat(500)}"}}""")!!.length)
        assertNull(mensajeDeError("<html>Bad Gateway</html>"))
        assertEquals("HTTP 400: API key not valid", ErrorHttp(400, "API key not valid").message)
    }

    @Test fun solo_se_prueba_otro_modelo_si_el_fallo_no_es_de_la_clave_o_la_peticion() {
        for (codigo in listOf(429, 404, 500)) assertTrue("$codigo", debeProbarOtroModelo(codigo))
        for (codigo in listOf(400, 401, 403)) assertFalse("$codigo", debeProbarOtroModelo(codigo))
    }

    @Test fun el_esquema_para_gemini_marca_lo_nulo_con_nullable() {
        val g = LectorIA.paraGemini(LectorIA.esquemaLista())
        assertEquals("OBJECT", g.getString("type"))
        val campos = g.getJSONObject("properties").getJSONObject("articulos").getJSONObject("items").getJSONObject("properties")
        val cantidad = campos.getJSONObject("cantidad")
        assertEquals("NUMBER", cantidad.getString("type"))
        assertTrue(cantidad.getBoolean("nullable"))
        val unidad = campos.getJSONObject("unidad")
        assertTrue(unidad.getBoolean("nullable"))
        val valores = unidad.getJSONArray("enum")
        assertEquals(LectorIA.UNIDADES.size, valores.length())
        for (i in 0 until valores.length()) assertFalse(valores.isNull(i))
        assertFalse(campos.getJSONObject("texto").has("nullable"))
    }

    @Test fun el_esquema_para_gemini_no_lleva_additionalProperties_en_ningun_nivel() {
        for (esquema in listOf(LectorIA.esquemaLista(), LectorIA.esquemaTicket())) {
            assertTrue(contiene(esquema, "additionalProperties"))  // el original sí (Claude lo exige)
            assertFalse(contiene(LectorIA.paraGemini(esquema), "additionalProperties"))
        }
    }

    private fun contiene(json: Any?, clave: String): Boolean = when (json) {
        is JSONObject -> json.has(clave) || json.keys().asSequence().any { contiene(json.get(it), clave) }
        is JSONArray -> (0 until json.length()).any { contiene(json.get(it), clave) }
        else -> false
    }
}
