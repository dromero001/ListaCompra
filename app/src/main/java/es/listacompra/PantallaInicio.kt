package es.listacompra

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.listacompra.datos.Articulo
import es.listacompra.logica.Periodo
import es.listacompra.logica.cantidadTexto
import es.listacompra.logica.euros
import es.listacompra.logica.numero
import es.listacompra.logica.resumir
import java.time.LocalTime

val Verde = Color(0xFF2E7D32)
val VerdeOscuro = Color(0xFF1B5E20)
val VerdeClaro = Color(0xFFE8F5E9)

private data class Opcion(val titulo: String, val detalle: String, val icono: ImageVector, val color: Color, val accion: () -> Unit)

@Composable
fun PantallaInicio(casa: Casa, nav: Navegacion) {
    val articulos by casa.articulos.collectAsState()
    val compras by casa.compras.collectAsState()
    val productos by casa.productos.collectAsState()
    val tickets by casa.tickets.collectAsState()
    val expresiones by casa.expresiones.collectAsState()
    val contexto = LocalContext.current
    var elegirTienda by remember { mutableStateOf(false) }
    val porComprar = articulos.count { !it.comprado }
    val semana = resumir(compras, productos.associate { it.id to it.nombre }, Periodo.SEMANA)

    val fotoLista = escanerDeDocumentos({ uri -> casa.leerFotoDeLista(uri) { nav.ir(Pantalla.RevisarLista(it)) } }, casa::avisar)
    val fotoTicket = escanerDeDocumentos({ uri ->
        casa.leerFotoDeTicket(uri, { textoDeLaFoto(contexto, it) }) { nav.ir(Pantalla.RevisarTicket(it)) }
    }, casa::avisar)

    val opciones = listOf(
        Opcion("Lista de la compra", if (porComprar == 0) "Vacía" else "$porComprar por comprar", Icons.AutoMirrored.Filled.ListAlt, Color(0xFF2E7D32)) { nav.pestana(Pantalla.Lista) },
        Opcion("Foto de la lista", "Escrita a mano", Icons.Filled.CameraAlt, Color(0xFF00897B), fotoLista),
        Opcion("Foto del ticket", "Al pagar", Icons.Filled.Receipt, Color(0xFFEF6C00), fotoTicket),
        Opcion("Tickets", "${tickets.size} guardados", Icons.Filled.ReceiptLong, Color(0xFF6D4C41)) { nav.pestana(Pantalla.Tickets) },
        Opcion("Productos", "Histórico y precios", Icons.Filled.Inventory2, Color(0xFF3949AB)) { nav.pestana(Pantalla.Productos) },
        Opcion("Estadísticas", "Por tienda y semana", Icons.Filled.BarChart, Color(0xFF8E24AA)) { nav.pestana(Pantalla.Estadisticas) },
        Opcion("Mis expresiones", "${expresiones.size} guardadas", Icons.Filled.ChatBubbleOutline, Color(0xFF00838F)) { nav.ir(Pantalla.Expresiones) },
        Opcion("Ajustes", if (casa.ajustes.emparejado) "Servidor conectado" else "Claves de IA y servidor", Icons.Filled.Settings, Color(0xFF546E7A)) { nav.ir(Pantalla.Ajustes) },
        Opcion("Ayuda", "Cómo se usa", Icons.AutoMirrored.Filled.HelpOutline, Color(0xFF0277BD)) { nav.ir(Pantalla.Ayuda) },
    )

    Marco(casa, nav, "ListaCompra") { relleno ->
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.padding(relleno).fillMaxSize(),
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(2) }) { Cabecera(porComprar, semana.total, semana.tickets) }
            item(span = { GridItemSpan(2) }) {
                Button(onClick = { elegirTienda = true }, Modifier.fillMaxWidth().height(64.dp),
                    shape = RoundedCornerShape(20.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF6C00))) {
                    Icon(Icons.Filled.ShoppingCart, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Empezar a comprar", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            items(opciones) { o -> Tarjeta(o) }
        }
    }
    if (elegirTienda) DialogoTienda(casa, { elegirTienda = false }) { nav.ir(Pantalla.Compra) }
}

@Composable
private fun Cabecera(porComprar: Int, gastoSemana: Double, ticketsSemana: Int) {
    val hora = LocalTime.now().hour
    val saludo = when { hora < 6 -> "Buenas noches"; hora < 14 -> "Buenos días"; hora < 21 -> "Buenas tardes"; else -> "Buenas noches" }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF43A047), VerdeOscuro))).padding(20.dp)) {
        Column {
            Text(saludo, color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(if (porComprar == 0) "La lista está al día" else "Te quedan $porComprar cosas por comprar",
                color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pastilla("Esta semana", euros(gastoSemana))
                Pastilla("Tickets", ticketsSemana.toString())
            }
        }
    }
}

@Composable
private fun Pastilla(titulo: String, valor: String) {
    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.18f)).padding(12.dp, 8.dp)) {
        Text(titulo, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(valor, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Tarjeta(o: Opcion) {
    ElevatedCard(Modifier.fillMaxWidth().aspectRatio(1.15f).clickable(onClick = o.accion), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(o.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(o.icono, null, tint = o.color, modifier = Modifier.size(26.dp))
            }
            Column {
                Text(o.titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(o.detalle, color = Color.Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Elegir la tienda para empezar a comprar: las de siempre con un toque, o una nueva. */
@Composable
fun DialogoTienda(casa: Casa, cerrar: () -> Unit, alElegir: () -> Unit) {
    val tiendas by casa.tiendas.collectAsState()
    var nueva by remember { mutableStateOf("") }
    val conocidas = tiendas.map { it.nombre }
    val sugeridas = listOf("Eroski", "Mercadona", "Lidl", "BM", "Aldi").filter { s -> conocidas.none { es.listacompra.logica.normalizar(it).contains(es.listacompra.logica.normalizar(s)) } }
    AlertDialog(onDismissRequest = cerrar, title = { Text("¿En qué tienda estás?") }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tiendas, key = { it.id }) { t ->
                FilaTienda(t.nombre) { casa.elegirTienda(t.id); cerrar(); alElegir() }
            }
            items(sugeridas) { s ->
                FilaTienda(s, nueva = true) { casa.crearTienda(s); cerrar(); alElegir() }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(nueva, { nueva = it }, Modifier.weight(1f), singleLine = true, label = { Text("Otra tienda") })
                    TextButton(onClick = { if (nueva.isNotBlank()) { casa.crearTienda(nueva); cerrar(); alElegir() } }) { Text("Usar") }
                }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } })
}

@Composable
private fun FilaTienda(nombre: String, nueva: Boolean = false, alPulsar: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = alPulsar), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = if (nueva) Color(0xFFF5F5F5) else VerdeClaro)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Store, null, tint = Verde)
            Spacer(Modifier.width(10.dp))
            Text(nombre, fontWeight = FontWeight.Medium, fontSize = 17.sp)
        }
    }
}

/** Modo compra: lo que falta, grande y fácil de marcar con el pulgar; al terminar, la foto del ticket. */
@Composable
fun PantallaCompra(casa: Casa, nav: Navegacion) {
    val articulos by casa.articulos.collectAsState()
    val tiendas by casa.tiendas.collectAsState()
    val tiendaActual by casa.tiendaActual.collectAsState()
    val contexto = LocalContext.current
    var terminar by remember { mutableStateOf(false) }
    var cambiarTienda by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Articulo?>(null) }
    val nombreTienda = tiendas.firstOrNull { it.id == tiendaActual }?.nombre ?: "Tienda"
    val faltan = articulos.filter { !it.comprado }
    val enCarro = articulos.filter { it.comprado }
    val fotoTicket = escanerDeDocumentos({ uri ->
        casa.leerFotoDeTicket(uri, { textoDeLaFoto(contexto, it) }) { nav.cambiar(Pantalla.RevisarTicket(it)) }
    }, casa::avisar)

    Marco(casa, nav, "Comprando en $nombreTienda", conBarra = false, abajo = {
        Button(onClick = { terminar = true }, Modifier.fillMaxWidth().padding(16.dp).height(56.dp), shape = RoundedCornerShape(18.dp)) {
            Icon(Icons.Filled.CheckCircle, null); Spacer(Modifier.width(8.dp)); Text("Terminar compra", fontSize = 18.sp)
        }
    }) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize().animateContentSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val total = articulos.size.coerceAtLeast(1)
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${enCarro.size} de ${articulos.size} en el carro", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedButton(onClick = { cambiarTienda = true }) { Text("Cambiar tienda") }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { enCarro.size / total.toFloat() }, Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)))
                }
            }
            if (faltan.isEmpty()) item {
                Text("🎉 ¡Ya está todo en el carro!", Modifier.padding(vertical = 24.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Verde)
            }
            items(faltan, key = { it.id }) { a -> TarjetaDeCompra(casa, a, false) { editando = a } }
            if (enCarro.isNotEmpty()) {
                item { Text("En el carro", Modifier.padding(top = 12.dp), color = Color.Gray, fontWeight = FontWeight.Bold) }
                items(enCarro, key = { it.id }) { a -> TarjetaDeCompra(casa, a, true) { editando = a } }
            }
        }
    }
    editando?.let { a -> DialogoArticulo(casa, a) { editando = null } }
    if (cambiarTienda) DialogoTienda(casa, { cambiarTienda = false }) {}
    if (terminar) AlertDialog(onDismissRequest = { terminar = false }, title = { Text("¿Terminar la compra en $nombreTienda?") },
        text = { Text(if (faltan.isEmpty()) "Todo está en el carro." else "Quedan ${faltan.size} cosas en la lista para otra tienda u otro día.\n\nHaz la foto del ticket para guardar los precios.") },
        confirmButton = {
            Button(onClick = { terminar = false; casa.elegirTienda(""); fotoTicket() }) {
                Icon(Icons.Filled.Receipt, null); Spacer(Modifier.width(6.dp)); Text("Foto del ticket")
            }
        },
        dismissButton = { TextButton(onClick = { terminar = false; casa.elegirTienda(""); nav.atras() }) { Text("Más tarde") } })
}

@Composable
private fun TarjetaDeCompra(casa: Casa, a: Articulo, enCarro: Boolean, editar: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { casa.marcar(a, !a.comprado) }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = if (enCarro) Color(0xFFF1F1F1) else Color.White),
        elevation = CardDefaults.cardElevation(if (enCarro) 0.dp else 2.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (enCarro) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                tint = if (enCarro) Verde else Color.LightGray, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).clickable(onClick = editar)) {
                Text(a.texto, fontSize = 19.sp, fontWeight = if (enCarro) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (enCarro) Color.Gray else Color.Unspecified)
                a.detalle?.let { Text(it, color = Color.Gray, fontSize = 14.sp) }
            }
            if (a.cantidad != null && a.cantidad > 1 && !enCarro) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { casa.sumar(a, -1.0) }) { Text("−", fontSize = 22.sp) }
                    Text("${numero(a.cogido)}/${cantidadTexto(a.cantidad, a.unidad)}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    TextButton(onClick = { casa.sumar(a, 1.0) }) { Text("+", fontSize = 22.sp) }
                }
            } else if (a.cantidad != null) {
                Text(cantidadTexto(a.cantidad, a.unidad), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        }
    }
}

