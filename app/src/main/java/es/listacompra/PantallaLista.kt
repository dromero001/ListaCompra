package es.listacompra

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import es.listacompra.datos.Articulo
import es.listacompra.logica.cantidadTexto
import es.listacompra.logica.numero

/** Marco común: barra de arriba (con «atrás» si no es la lista), avisos abajo y el «trabajando…». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Marco(casa: Casa, nav: Navegacion, titulo: String, acciones: @Composable () -> Unit = {},
          abajo: @Composable () -> Unit = {}, conBarra: Boolean = true, contenido: @Composable (PaddingValues) -> Unit) {
    val avisos = remember { SnackbarHostState() }
    val mensaje by casa.mensaje.collectAsState()
    val ocupado by casa.ocupado.collectAsState()
    LaunchedEffect(mensaje) {
        mensaje?.let { avisos.showSnackbar(it); casa.mensaje.value = null }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo, maxLines = 1) },
                navigationIcon = {
                    if (nav.pila.size > 1) IconButton(onClick = { nav.atras() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás")
                    }
                },
                actions = { acciones() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White, actionIconContentColor = Color.White,
                    navigationIconContentColor = Color.White),
            )
        },
        snackbarHost = { SnackbarHost(avisos) },
        bottomBar = {
            Column {
                abajo()
                if (conBarra) BarraDeNavegacion(nav)
            }
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize()) {
            contenido(relleno)
            ocupado?.let {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.background(Color.White).padding(24.dp)) {
                        CircularProgressIndicator()
                        Spacer(Modifier.padding(6.dp))
                        Text(it)
                    }
                }
            }
        }
    }
}

/** Barra de abajo, siempre a mano: Inicio · Lista · Tickets · Productos · Estadísticas. */
@Composable
fun BarraDeNavegacion(nav: Navegacion) {
    val pestanas = listOf(
        Triple(Pantalla.Inicio, "Inicio", Icons.Filled.Home),
        Triple(Pantalla.Lista, "Lista", Icons.AutoMirrored.Filled.ListAlt),
        Triple(Pantalla.Tickets, "Tickets", Icons.Filled.Receipt),
        Triple(Pantalla.Productos, "Productos", Icons.Filled.Inventory2),
        Triple(Pantalla.Estadisticas, "Gastos", Icons.Filled.BarChart),
    )
    val enUso = nav.pila.lastOrNull { p -> pestanas.any { it.first == p } } ?: Pantalla.Inicio
    NavigationBar(containerColor = Color.White) {
        pestanas.forEach { (p, texto, icono) ->
            NavigationBarItem(selected = enUso == p, onClick = { nav.pestana(p) },
                icon = { Icon(icono, texto) }, label = { Text(texto, maxLines = 1) })
        }
    }
}

@Composable
fun PantallaLista(casa: Casa, nav: Navegacion) {
    val lista by casa.lista.collectAsState()
    val articulos by casa.articulos.collectAsState()
    val tiendas by casa.tiendas.collectAsState()
    val pendientesSync by casa.pendientes.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Articulo?>(null) }
    var nuevo by remember { mutableStateOf("") }
    var confirmarNueva by remember { mutableStateOf(false) }
    var elegirTienda by remember { mutableStateOf(false) }

    val fotoLista = escanerDeDocumentos({ uri -> casa.leerFotoDeLista(uri) { nav.ir(Pantalla.RevisarLista(it)) } }, casa::avisar)

    Marco(casa, nav, lista?.nombre ?: "Lista", acciones = {
        IconButton(onClick = fotoLista) { Icon(Icons.Filled.CameraAlt, "Foto de la lista") }
        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Más") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Mis expresiones") }, onClick = { menu = false; nav.ir(Pantalla.Expresiones) })
            DropdownMenuItem(text = { Text("Empezar lista nueva") }, onClick = { menu = false; confirmarNueva = true })
        }
    }, abajo = {
        if (articulos.any { !it.comprado }) {
            androidx.compose.material3.Button(onClick = { elegirTienda = true },
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(52.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFEF6C00))) {
                Icon(Icons.Filled.ShoppingCart, null); Spacer(Modifier.width(8.dp)); Text("Empezar a comprar", fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().imePadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(nuevo, { nuevo = it }, Modifier.weight(1f), placeholder = { Text("Añadir (p. ej. «6 leche»)") },
                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { casa.anadirTexto(nuevo); nuevo = "" }))
            IconButton(onClick = { casa.anadirTexto(nuevo); nuevo = "" }) { Icon(Icons.AutoMirrored.Filled.Send, "Añadir") }
        }
    }) { relleno ->
        Column(Modifier.padding(relleno).fillMaxSize()) {
            if (pendientesSync > 0 && casa.ajustes.emparejado) {
                Text("$pendientesSync cambios sin subir al servidor", style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray, modifier = Modifier.padding(horizontal = 12.dp))
            }
            val porComprar = articulos.filter { !it.comprado }
            val comprados = articulos.filter { it.comprado }
            if (articulos.isEmpty()) {
                Text("La lista está vacía. Haz una foto de la lista escrita a mano (📷) o escribe abajo lo que necesitas.",
                    Modifier.padding(24.dp), color = Color.Gray)
            }
            LazyColumn(Modifier.weight(1f)) {
                items(porComprar, key = { it.id }) { a -> FilaArticulo(casa, a, tiendas.associate { it.id to it.nombre }) { editando = a } }
                if (comprados.isNotEmpty()) {
                    item { Text("En el carro (${comprados.size})", Modifier.padding(12.dp, 16.dp, 12.dp, 4.dp),
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                    items(comprados, key = { it.id }) { a -> FilaArticulo(casa, a, tiendas.associate { it.id to it.nombre }) { editando = a } }
                }
            }
        }
    }
    editando?.let { a -> DialogoArticulo(casa, a) { editando = null } }
    if (elegirTienda) DialogoTienda(casa, { elegirTienda = false }) { nav.ir(Pantalla.Compra) }
    if (confirmarNueva) AlertDialog(onDismissRequest = { confirmarNueva = false },
        title = { Text("¿Empezar una lista nueva?") },
        text = { Text("La lista actual se cierra (sigue en el histórico) y se empieza una vacía.") },
        confirmButton = { TextButton(onClick = { confirmarNueva = false; casa.nuevaLista() }) { Text("Empezar") } },
        dismissButton = { TextButton(onClick = { confirmarNueva = false }) { Text("Cancelar") } })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaArticulo(casa: Casa, a: Articulo, tiendas: Map<String, String>, editar: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = { casa.marcar(a, !a.comprado) }, onLongClick = editar)
        .padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(a.comprado, { casa.marcar(a, it) })
        Column(Modifier.weight(1f)) {
            Text(a.texto, style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (a.comprado) TextDecoration.LineThrough else null,
                color = if (a.comprado) Color.Gray else Color.Unspecified)
            val extra = listOfNotNull(a.detalle, a.tiendaId?.let { tiendas[it] }?.let { "en $it" }).joinToString(" · ")
            if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        if (a.cantidad != null && a.cantidad > 1) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { casa.sumar(a, -1.0) }) { Icon(Icons.Filled.Remove, "Uno menos") }
                Text("${numero(a.cogido)}/${cantidadTexto(a.cantidad, a.unidad)}", fontWeight = FontWeight.Bold)
                IconButton(onClick = { casa.sumar(a, 1.0) }) { Icon(Icons.Filled.Add, "Uno más") }
            }
        } else if (a.cantidad != null) {
            Text(cantidadTexto(a.cantidad, a.unidad), Modifier.padding(end = 12.dp), fontWeight = FontWeight.Bold)
        }
    }
}

/** Editar un artículo: texto, producto, detalle, cantidad y «recordar esta expresión». */
@Composable
fun DialogoArticulo(casa: Casa, a: Articulo, cerrar: () -> Unit) {
    val productos by casa.productos.collectAsState()
    var texto by remember { mutableStateOf(a.texto) }
    var nombre by remember { mutableStateOf(productos.firstOrNull { it.id == a.productoId }?.nombre ?: a.texto) }
    var detalle by remember { mutableStateOf(a.detalle.orEmpty()) }
    var cantidad by remember { mutableStateOf(a.cantidad?.let { numero(it) }.orEmpty()) }
    var unidad by remember { mutableStateOf(a.unidad.orEmpty()) }
    var recordar by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = cerrar, title = { Text("Editar") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(texto, { texto = it }, label = { Text("Lo que pone en la lista") }, singleLine = true)
            OutlinedTextField(nombre, { nombre = it }, label = { Text("Producto (p. ej. «Leche»)") }, singleLine = true)
            OutlinedTextField(detalle, { detalle = it }, label = { Text("Detalle (p. ej. «sin lactosa»)") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(cantidad, { cantidad = it }, Modifier.weight(1f), label = { Text("Cantidad") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                OutlinedTextField(unidad, { unidad = it }, Modifier.weight(1f), label = { Text("Unidad (kg, ud…)") }, singleLine = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(recordar, { recordar = it })
                Text("Recordar «${texto.trim()}» como «${nombre.trim()}${if (detalle.isNotBlank()) ", ${detalle.trim()}" else ""}» siempre",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }, confirmButton = {
        TextButton(onClick = {
            casa.guardarArticulo(a, texto, nombre, detalle, cantidad.replace(',', '.').toDoubleOrNull(), unidad, recordar)
            cerrar()
        }) { Text("Guardar") }
    }, dismissButton = {
        Row {
            TextButton(onClick = { casa.borrarArticulo(a); cerrar() }) { Text("Quitar", color = Color(0xFFC62828)) }
            TextButton(onClick = cerrar) { Text("Cancelar") }
        }
    })
}
