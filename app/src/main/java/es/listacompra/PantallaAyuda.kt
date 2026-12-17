package es.listacompra

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private data class Tema(val titulo: String, val icono: ImageVector, val color: Color, val puntos: List<String>)

private val TEMAS = listOf(
    Tema("Primeros pasos", Icons.Filled.Key, Color(0xFF546E7A), listOf(
        "Para leer fotos con IA hay dos formas (basta con una):",
        "• Con tu clave de Gemini, gratis: Ajustes → Inteligencia artificial → pega la clave de aistudio.google.com.",
        "• Con el servidor de casa (para compartir en familia): Ajustes → Escanear QR del servidor, con Tailscale conectado.",
        "Sin ninguna de las dos, puedes escribir la lista a mano y el ticket se lee en el propio móvil (con menos precisión).")),
    Tema("Hacer la lista", Icons.AutoMirrored.Filled.ListAlt, Color(0xFF2E7D32), listOf(
        "Escribe abajo en la Lista: vale «leche», «6 leche», «leche x6» o «2 kg naranjas». La cantidad es opcional.",
        "Mantén pulsado un artículo para cambiar el producto, el detalle («sin lactosa») o la cantidad, o para quitarlo.",
        "Lista → ⋮ → «Empezar lista nueva» cierra la actual; sus tickets y precios se quedan en el histórico.")),
    Tema("Foto de la lista escrita a mano", Icons.Filled.CameraAlt, Color(0xFF00897B), listOf(
        "Toca «Foto de la lista» y encuadra la hoja: el escáner la recorta solo. Si es larga, haz varias fotos seguidas.",
        "Revisa lo leído: toca una línea para corregirla y desmarca las que no quieras. Luego «Añadir a la lista».")),
    Tema("Mis expresiones", Icons.Filled.ChatBubbleOutline, Color(0xFF00838F), listOf(
        "Son vuestras formas de apuntar: «leche de la mía» → Leche · sin lactosa.",
        "Se crean marcando «Recordar … siempre» al corregir un artículo, o desde Mis expresiones (+). Se aplican solas.")),
    Tema("En la tienda", Icons.Filled.ShoppingCart, Color(0xFFEF6C00), listOf(
        "«Empezar a comprar» → elige la tienda → toca cada artículo al meterlo en el carro.",
        "Si tiene cantidad (6 bricks), usa − y + para ir sumando. Lo que no encuentres se queda para otra tienda.",
        "«Terminar compra» te ofrece hacer la foto del ticket. Funciona sin cobertura: se sube después.")),
    Tema("El ticket", Icons.Filled.Receipt, Color(0xFF6D4C41), listOf(
        "«Foto del ticket»: si es largo, en varias fotos de arriba abajo; se unen solas.",
        "Arriba verás ✅ si las líneas suman el total o ⚠️ si falta algo. Revisa sobre todo el «Producto» de cada línea.",
        "Lo que corrijas se aprende para los próximos tickets de esa cadena («✓ aprendido»). Al guardar, se marca la lista.")),
    Tema("Productos e histórico", Icons.Filled.Inventory2, Color(0xFF3949AB), listOf(
        "Cada producto muestra cuánto has gastado, cada compra con su tienda y precio, y la tienda más barata vista.",
        "«Mi preferida» guarda la variante de la familia («sin lactosa»).")),
    Tema("Gastos y estadísticas", Icons.Filled.BarChart, Color(0xFF8E24AA), listOf(
        "Elige el periodo (esta semana, la pasada, el mes o todo) y verás el gasto por tienda, día, semana y producto.")),
    Tema("En familia", Icons.Filled.Groups, Color(0xFF5E35B1), listOf(
        "Con el servidor de casa, todos los móviles ven la misma lista y los mismos tickets.",
        "Se sincroniza al hacer cambios y cada 15 minutos; en Ajustes puedes forzarlo. Si dos personas cambian lo mismo, se queda lo último.")),
)

@Composable
fun PantallaAyuda(casa: Casa, nav: Navegacion) {
    var abierto by remember { mutableStateOf<String?>("Primeros pasos") }
    var guia by remember { mutableStateOf(false) }
    Marco(casa, nav, "Ayuda", conBarra = false) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedButton(onClick = { guia = true }, Modifier.fillMaxWidth()) { Text("Ver otra vez la guía de bienvenida") }
            }
            items(TEMAS) { t ->
                val desplegado = abierto == t.titulo
                Card(Modifier.fillMaxWidth().animateContentSize().clickable { abierto = if (desplegado) null else t.titulo },
                    shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(CircleShape).background(t.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                Icon(t.icono, null, tint = t.color)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(t.titulo, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Icon(if (desplegado) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                        }
                        if (desplegado) {
                            Spacer(Modifier.height(8.dp))
                            t.puntos.forEach { Text(it, Modifier.padding(vertical = 3.dp), fontSize = 15.sp) }
                        }
                    }
                }
            }
        }
    }
    if (guia) GuiaDeBienvenida { guia = false }
}

// ---------- guía de la primera vez ----------

fun bienvenidaVista(contexto: Context): Boolean =
    contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("bienvenida_vista", false)

fun marcarBienvenidaVista(contexto: Context) =
    contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putBoolean("bienvenida_vista", true).apply()

private val PASOS = listOf(
    Triple(Icons.Filled.CameraAlt, "Haz una foto a la lista", "Escrita a mano, como siempre. La app la lee y la convierte en una lista para marcar."),
    Triple(Icons.Filled.ShoppingCart, "Márcala en la tienda", "«Empezar a comprar», elige la tienda y toca cada cosa al meterla en el carro."),
    Triple(Icons.Filled.Receipt, "Foto al ticket", "Al pagar. La app aprende los precios de cada tienda y marca lo comprado."),
    Triple(Icons.Filled.BarChart, "Mira cuánto gastas", "Por semana, por tienda y por producto, y dónde sale más barato cada cosa."),
    Triple(Icons.Filled.Key, "Un último paso", "Para leer fotos con IA: pon tu clave gratuita de Gemini en Ajustes, o empareja el móvil con el servidor de casa."),
)

@Composable
fun GuiaDeBienvenida(cerrar: () -> Unit) {
    var paso by remember { mutableIntStateOf(0) }
    val (icono, titulo, texto) = PASOS[paso]
    Dialog(onDismissRequest = cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(28.dp)).background(Color.White)) {
            Box(Modifier.fillMaxWidth().height(170.dp).background(Brush.linearGradient(listOf(Color(0xFF43A047), VerdeOscuro))),
                contentAlignment = Alignment.Center) {
                Icon(icono, null, tint = Color.White, modifier = Modifier.size(84.dp))
            }
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(texto, fontSize = 16.sp, textAlign = TextAlign.Center, color = Color.DarkGray)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PASOS.indices.forEach { i ->
                        Box(Modifier.size(if (i == paso) 10.dp else 8.dp).clip(CircleShape)
                            .background(if (i == paso) Verde else Color.LightGray))
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = cerrar) { Text("Saltar") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { if (paso < PASOS.lastIndex) paso++ else cerrar() }) {
                        Text(if (paso < PASOS.lastIndex) "Siguiente" else "¡Empezar!")
                    }
                }
            }
        }
    }
}
