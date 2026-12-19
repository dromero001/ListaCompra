package es.listacompra.red

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El JSON de la lectura (del servidor o de la IA directa) a los datos de la app. */
class RespuestasTest {

    @Test fun ticket_sin_precio_unitario_ni_nombre_de_tienda() {
        val t = ticketDe(JSONObject("""{"tienda": {"nombre": "", "cadena": null, "direccion": null, "nif": null},
            "fecha": "2026-12-16", "hora": null, "total": null,
            "lineas": [{"texto": "PAN", "cantidad": 1, "unidad": "ud", "precio_unitario": null, "importe": 1.6,
                        "descuento": 0, "generico": "Pan", "concreto": "Barra de pan"},
                       {"texto": "TOMATE", "cantidad": 1.5, "unidad": "kg", "importe": 3.0, "descuento": 0.2,
                        "generico": "Tomate", "concreto": "Tomate rama"}]}"""), "ia")
        assertEquals("Tienda", t.tienda)
        assertNull(t.cadena)
        assertNull(t.hora)
        assertNull(t.total)
        assertNull(t.lineas[0].precioUnitario)  // null en el JSON
        assertNull(t.lineas[1].precioUnitario)  // sin el campo
        assertEquals(1.5, t.lineas[1].cantidad, 0.0)
        assertEquals(0.2, t.lineas[1].descuento, 0.0)
        assertEquals("ia", t.leidoCon)
    }

    @Test fun articulos_sin_texto_se_descartan() {
        val a = articulosDe(JSONObject("""{"articulos": [
            {"texto": "  ", "nombre": "Nada", "cantidad": null, "unidad": null, "nota": null},
            {"texto": "2 kg manzanas", "nombre": "Manzana", "cantidad": 2, "unidad": "kg", "nota": null},
            {"texto": "pan", "nombre": "Pan", "cantidad": null, "unidad": null, "nota": "integral"}]}"""))
        assertEquals(listOf("2 kg manzanas", "pan"), a.map { it.texto })
        assertEquals(ArticuloLeido("2 kg manzanas", "Manzana", 2.0, "kg", null), a[0])
        assertEquals(ArticuloLeido("pan", "Pan", null, null, "integral"), a[1])
    }
}
