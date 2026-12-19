package es.listacompra

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.listacompra.datos.Expresion
import es.listacompra.logica.Fila
import es.listacompra.logica.Periodo
import es.listacompra.logica.cantidadTexto
import es.listacompra.logica.euros
import es.listacompra.logica.resumir
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private fun fechaBonita(iso: String): String = runCatching {
    val d = LocalDate.parse(iso)
    "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year)
}.getOrDefault(iso)

@Composable
private fun FilaDeDos(izquierda: String, derecha: String, abajo: String? = null, alPulsar: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().let { if (alPulsar != null) it.clickable(onClick = alPulsar) else it }.padding(12.dp, 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(izquierda, Modifier.weight(1f))
            Text(derecha, fontWeight = FontWeight.Bold)
        }
        abajo?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
    }
}

@Composable
fun PantallaTickets(casa: Casa, nav: Navegacion) {
    val tickets by casa.tickets.collectAsState()
    val tiendas by casa.tiendas.collectAsState()
    val nombres = tiendas.associate { it.id to it.nombre }
    val alcance = rememberCoroutineScope()
    Marco(casa, nav, "Tickets") { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize()) {
            if (tickets.isEmpty()) item { Text("Aún no hay tickets. Usa 🧾 en la lista para hacer una foto del ticket.", Modifier.padding(24.dp), color = Color.Gray) }
            items(tickets, key = { it.id }) { t ->
                FilaDeDos("${fechaBonita(t.fecha)} · ${nombres[t.tiendaId] ?: "?"}", euros(t.total),
                    if (t.leidoCon == "movil") "leído en el móvil" else null) {
                    alcance.launch { nav.ir(Pantalla.RevisarTicket(casa.borradorDe(t))) }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun PantallaProductos(casa: Casa, nav: Navegacion) {
    val productos by casa.productos.collectAsState()
    val compras by casa.compras.collectAsState()
    var buscar by remember { mutableStateOf("") }
    val porProducto = compras.groupBy { it.productoId }
    Marco(casa, nav, "Productos") { relleno ->
        Column(Modifier.padding(relleno).fillMaxSize()) {
            OutlinedTextField(buscar, { buscar = it }, Modifier.fillMaxWidth().padding(8.dp), label = { Text("Buscar") }, singleLine = true)
            LazyColumn {
                items(productos.filter { buscar.isBlank() || es.listacompra.logica.normalizar(it.nombre).contains(es.listacompra.logica.normalizar(buscar)) },
                    key = { it.id }) { p ->
                    val suyas = porProducto[p.id].orEmpty()
                    val ultima = suyas.firstOrNull()
                    FilaDeDos(p.nombre + (p.preferido?.let { " ($it)" } ?: ""),
                        if (suyas.isEmpty()) "" else euros(suyas.sumOf { it.pagado }),
                        ultima?.let { "Última: ${fechaBonita(it.fecha)} en ${it.tiendaNombre}, ${euros(it.pagado)} · ${suyas.size} compras" }
                            ?: "Sin compras todavía") { nav.ir(Pantalla.Producto(p.id)) }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
fun PantallaProducto(casa: Casa, nav: Navegacion, id: String) {
    val productos by casa.productos.collectAsState()
    val compras by casa.compras.collectAsState()
    val p = productos.firstOrNull { it.id == id } ?: return
    val suyas = compras.filter { it.productoId == id }
    var preferido by remember(id) { mutableStateOf(p.preferido.orEmpty()) }
    Marco(casa, nav, p.nombre) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize()) {
            item {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(preferido, { preferido = it }, Modifier.weight(1f), singleLine = true,
                        label = { Text("Mi preferida (p. ej. «sin lactosa»)") })
                    TextButton(onClick = { casa.guardarPreferido(p, preferido); casa.avisar("Guardado") }) { Text("Guardar") }
                }
                if (suyas.isNotEmpty()) {
                    val porTienda = suyas.groupBy { it.tiendaNombre }.mapValues { (_, cs) ->
                        cs.filter { it.precioUnitario != null }.minOfOrNull { it.precioUnitario!! }
                    }.filterValues { it != null }
                    if (porTienda.size > 1) {
                        val barata = porTienda.minByOrNull { it.value!! }!!
                        Text("💡 Más barato visto: ${barata.key} (${euros(barata.value)} por unidad o kg)", Modifier.padding(12.dp, 4.dp),
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Total gastado: ${euros(suyas.sumOf { it.pagado })} en ${suyas.size} compras", Modifier.padding(12.dp, 4.dp))
                }
                HorizontalDivider()
            }
            items(suyas, key = { it.lineaId }) { c ->
                FilaDeDos("${fechaBonita(c.fecha)} · ${c.tiendaNombre}", euros(c.pagado),
                    listOfNotNull(c.concreto ?: c.texto, cantidadTexto(c.cantidad, c.unidad).ifEmpty { null },
                        c.precioUnitario?.let { "${euros(it)}/${if (c.unidad == "kg") "kg" else "ud"}" },
                        if (c.descuento > 0) "dto. ${euros(c.descuento)}" else null).joinToString(" · "))
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun PantallaEstadisticas(casa: Casa, nav: Navegacion) {
    val compras by casa.compras.collectAsState()
    val productos by casa.productos.collectAsState()
    var periodo by remember { mutableStateOf(Periodo.SEMANA) }
    val r = resumir(compras, productos.associate { it.id to it.nombre }, periodo)
    Marco(casa, nav, "Estadísticas") { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize()) {
            item {
                LazyRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Periodo.entries.toList()) { p -> FilterChip(periodo == p, { periodo = p }, { Text(p.texto) }) }
                }
                Text("Total: ${euros(r.total)} en ${r.tickets} tickets", Modifier.padding(12.dp, 4.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            seccion("Por tienda", r.porTienda) { "${it.veces} tickets" }
            seccion("Por día", r.porDia.map { it.copy(nombre = fechaBonita(it.nombre)) }) { "${it.veces} tickets" }
            if (periodo == Periodo.MES || periodo == Periodo.TODO) seccion("Por semana", r.porSemana) { "${it.veces} tickets" }
            seccion("Por producto", r.porProducto) { f ->
                listOfNotNull(if (f.unidad != null) cantidadTexto(f.cantidad, f.unidad) else null, "${f.veces} compras").joinToString(" · ")
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.seccion(titulo: String, filas: List<Fila>, detalle: (Fila) -> String) {
    if (filas.isEmpty()) return
    item { Text(titulo, Modifier.padding(12.dp, 16.dp, 12.dp, 4.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
    items(filas) { f -> FilaDeDos(f.nombre, euros(f.total), detalle(f)) }
}

@Composable
fun PantallaExpresiones(casa: Casa, nav: Navegacion) {
    val expresiones by casa.expresiones.collectAsState()
    val productos by casa.productos.collectAsState()
    val nombres = productos.associate { it.id to it.nombre }
    var editando by remember { mutableStateOf<Pair<Expresion?, Boolean>?>(null) }
    Marco(casa, nav, "Mis expresiones", acciones = {
        IconButton(onClick = { editando = null to true }) { Icon(Icons.Filled.Add, "Nueva") }
    }) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize()) {
            item {
                Text("Lo que escribís a vuestra manera y lo que significa. Al leer la lista, «leche de la mía» se apunta " +
                    "como «Leche · sin lactosa».", Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            items(expresiones, key = { it.id }) { e ->
                FilaDeDos("«${e.texto}»", "", "→ ${nombres[e.productoId] ?: "?"}${e.detalle?.let { " · $it" } ?: ""}") { editando = e to true }
                HorizontalDivider()
            }
        }
    }
    editando?.let { (e, _) ->
        var texto by remember(e) { mutableStateOf(e?.texto.orEmpty()) }
        var nombre by remember(e) { mutableStateOf(e?.productoId?.let { nombres[it] }.orEmpty()) }
        var detalle by remember(e) { mutableStateOf(e?.detalle.orEmpty()) }
        AlertDialog(onDismissRequest = { editando = null }, title = { Text(if (e == null) "Nueva expresión" else "Editar expresión") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(texto, { texto = it }, label = { Text("Lo que se escribe («leche de la mía»)") }, singleLine = true)
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Producto («Leche»)") }, singleLine = true)
                OutlinedTextField(detalle, { detalle = it }, label = { Text("Detalle («sin lactosa»)") }, singleLine = true)
            }
        }, confirmButton = {
            TextButton(onClick = { if (texto.isNotBlank() && nombre.isNotBlank()) casa.guardarExpresion(e, texto, nombre, detalle); editando = null }) { Text("Guardar") }
        }, dismissButton = {
            Row {
                if (e != null) TextButton(onClick = { casa.borrarExpresion(e); editando = null }) { Text("Borrar", color = Color(0xFFC62828)) }
                TextButton(onClick = { editando = null }) { Text("Cancelar") }
            }
        })
    }
}

@Composable
fun PantallaAjustes(casa: Casa, nav: Navegacion) {
    val contexto = LocalContext.current
    val pendientes by casa.pendientes.collectAsState()
    val ocupado by casa.ocupado.collectAsState()
    var nombre by remember { mutableStateOf(casa.ajustes.nombreMovil.ifEmpty { Build.MODEL ?: "Móvil" }) }
    var conectado by remember { mutableStateOf<Boolean?>(null) }
    val servidor = remember { es.listacompra.red.Servidor(casa.ajustes) }
    LaunchedEffect(ocupado) { if (ocupado == null && casa.ajustes.emparejado) conectado = servidor.salud() }
    val alcance = rememberCoroutineScope()
    val galeria = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) alcance.launch {
            val qr = runCatching { qrDeLaImagen(contexto, uri) }.getOrNull()
            if (qr == null) casa.avisar("No encuentro ningún QR en esa imagen") else casa.emparejar(qr, nombre.ifBlank { "Móvil" })
        }
    }
    val claves by casa.claves.collectAsState()
    var claveGemini by remember { mutableStateOf("") }
    var claveClaude by remember { mutableStateOf("") }
    Marco(casa, nav, "Ajustes") { relleno ->
        Column(Modifier.padding(relleno).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { nav.ir(Pantalla.Ayuda) }, Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, null); Text("  Ayuda: cómo se usa la app")
            }
            HorizontalDivider()
            Text("Servidor de casa", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            if (casa.ajustes.emparejado) {
                Text(casa.ajustes.servidor, style = MaterialTheme.typography.bodySmall)
                Text(when (conectado) { true -> "✅ Conectado"; false -> "❌ No se llega al servidor (¿Tailscale activado? ¿PC encendido?)"; null -> "Comprobando…" })
                val ultima = casa.ajustes.ultimaSync
                Text(if (ultima == 0L) "Aún no se ha sincronizado" else "Última sincronización: " +
                    SimpleDateFormat("dd/MM HH:mm", Locale("es", "ES")).format(Date(ultima)))
                Text("Cambios sin subir: $pendientes")
                casa.ajustes.errorSync.takeIf { it.isNotEmpty() }?.let { Text("Último error: $it", color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall) }
                Button(onClick = { casa.sincronizarAhora() }) { Icon(Icons.Filled.Sync, null); Text("  Sincronizar ahora") }
            } else {
                Text("Este móvil no está emparejado con ningún servidor. Es opcional: sirve para compartir los datos en " +
                    "familia. Para emparejarlo necesitas Tailscale conectado en el móvil y el QR de emparejamiento del servidor.")
            }
            HorizontalDivider()
            OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre de este móvil") }, singleLine = true)
            OutlinedButton(onClick = {
                leerQr(contexto, { qr -> casa.emparejar(qr, nombre.ifBlank { "Móvil" }) }, casa::avisar)
            }) { Icon(Icons.Filled.QrCodeScanner, null); Text(if (casa.ajustes.emparejado) "  Volver a emparejar (QR)" else "  Escanear QR del servidor") }
            OutlinedButton(onClick = {
                galeria.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Icon(Icons.Filled.Image, null); Text("  Emparejar con una foto del QR") }
            Text("Si el QR solo lo tienes en este móvil (p. ej. en Telegram), guárdalo en la galería y usa «Emparejar con una foto del QR».",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            HorizontalDivider()
            Text("Inteligencia artificial", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Para leer las fotos de la lista y de los tickets. Si el móvil está emparejado, las lee el servidor de " +
                "casa; si no, o si el servidor falla, se usa tu clave. Las claves se guardan cifradas en este móvil y solo " +
                "se envían a Google o a Anthropic junto con la foto.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            CampoDeClave("Clave de Gemini (gratis)", claves.first, claveGemini, { claveGemini = it },
                "Consíguela en aistudio.google.com → «Get API key».",
                { casa.guardarClave(es.listacompra.ia.Cofre.GEMINI, claveGemini); claveGemini = "" },
                { casa.guardarClave(es.listacompra.ia.Cofre.GEMINI, null) })
            CampoDeClave("Clave de Claude (opcional, de pago)", claves.second, claveClaude, { claveClaude = it },
                "De respaldo si Gemini falla. Consíguela en console.anthropic.com → API keys.",
                { casa.guardarClave(es.listacompra.ia.Cofre.CLAUDE, claveClaude); claveClaude = "" },
                { casa.guardarClave(es.listacompra.ia.Cofre.CLAUDE, null) })
            HorizontalDivider()
            Text("ListaCompra " + runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull().orEmpty(),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

@Composable
private fun CampoDeClave(titulo: String, guardada: Boolean, valor: String, cambiar: (String) -> Unit, ayuda: String,
                         guardar: () -> Unit, borrar: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titulo + if (guardada) "  ✅ guardada" else "", fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(valor, cambiar, Modifier.weight(1f), singleLine = true,
                placeholder = { Text(if (guardada) "•••••••• (pega otra para cambiarla)" else "Pega aquí la clave") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                // teclado de contraseña: sin autocorrector ni sugerencias que aprendan la clave
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false))
            TextButton(onClick = guardar, enabled = valor.isNotBlank()) { Text("Guardar") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ayuda, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            if (guardada) TextButton(onClick = borrar) { Text("Borrar", color = Color(0xFFC62828)) }
        }
    }
}
