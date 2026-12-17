package es.listacompra

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import es.listacompra.logica.Propuesta
import es.listacompra.logica.cantidadTexto
import es.listacompra.logica.euros
import es.listacompra.logica.numero

private fun aNumero(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

@Composable
fun PantallaRevisarLista(casa: Casa, nav: Navegacion, propuestas: List<Propuesta>) {
    val filas = remember { mutableStateListOf(*propuestas.toTypedArray()) }
    val incluidas = remember { mutableStateListOf(*propuestas.map { true }.toTypedArray()) }
    var editando by remember { mutableStateOf<Int?>(null) }
    Marco(casa, nav, "Revisa la lista leída", conBarra = false, abajo = {
        Button(onClick = {
            casa.anadir(filas.filterIndexed { i, _ -> incluidas[i] })
            nav.atras()
        }, Modifier.fillMaxWidth().padding(12.dp)) { Text("Añadir ${incluidas.count { it }} a la lista") }
    }) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize()) {
            item {
                Text("Toca una línea para corregirla. Las que no quieras, desmárcalas.", Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            itemsIndexed(filas) { i, p ->
                Row(Modifier.fillMaxWidth().clickable { editando = i }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(incluidas[i], { incluidas[i] = it })
                    Column(Modifier.weight(1f)) {
                        Text(p.texto, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        Text(listOfNotNull(p.nombre, p.detalle).joinToString(" · "), fontWeight = FontWeight.Bold)
                    }
                    Text(cantidadTexto(p.cantidad, p.unidad), Modifier.padding(end = 12.dp))
                }
            }
        }
    }
    editando?.let { i ->
        val p = filas[i]
        var nombre by remember(i) { mutableStateOf(p.nombre) }
        var detalle by remember(i) { mutableStateOf(p.detalle.orEmpty()) }
        var cantidad by remember(i) { mutableStateOf(p.cantidad?.let { numero(it) }.orEmpty()) }
        var unidad by remember(i) { mutableStateOf(p.unidad.orEmpty()) }
        var recordar by remember(i) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { editando = null }, title = { Text("«${p.texto}»") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Producto") }, singleLine = true)
                OutlinedTextField(detalle, { detalle = it }, label = { Text("Detalle (p. ej. «sin lactosa»)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(cantidad, { cantidad = it }, Modifier.weight(1f), label = { Text("Cantidad") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(unidad, { unidad = it }, Modifier.weight(1f), label = { Text("Unidad") }, singleLine = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(recordar, { recordar = it })
                    Text("Recordar «${p.texto}» así siempre", style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirmButton = {
            TextButton(onClick = {
                filas[i] = p.copy(nombre = nombre.trim(), productoId = null, detalle = detalle.trim().ifEmpty { null },
                    cantidad = aNumero(cantidad), unidad = unidad.trim().ifEmpty { null })
                if (recordar) casa.guardarExpresion(null, p.texto, nombre, detalle)
                editando = null
            }) { Text("Vale") }
        }, dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar") } })
    }
}

@Composable
fun PantallaRevisarTicket(casa: Casa, nav: Navegacion, borrador: TicketBorrador) {
    var tienda by remember { mutableStateOf(borrador.tienda) }
    var fecha by remember { mutableStateOf(borrador.fecha) }
    var total by remember { mutableStateOf(borrador.total?.let { "%.2f".format(it).replace('.', ',') }.orEmpty()) }
    val lineas = remember { mutableStateListOf(*borrador.lineas.toTypedArray()) }
    var borrar by remember { mutableStateOf(false) }
    val actual = borrador.copy(tienda = tienda, fecha = fecha, total = aNumero(total), lineas = lineas.toList())
    Marco(casa, nav, if (borrador.id == null) "Revisa el ticket" else "Ticket", conBarra = false, acciones = {
        if (borrador.id != null) IconButton(onClick = { borrar = true }) { Icon(Icons.Filled.Delete, "Borrar ticket") }
    }, abajo = {
        Button(onClick = { casa.guardarTicket(actual) { nav.atras() } }, Modifier.fillMaxWidth().padding(12.dp),
            enabled = tienda.isNotBlank() && lineas.isNotEmpty()) { Text("Guardar ticket (${euros(actual.suma)})") }
    }) { relleno ->
        LazyColumn(Modifier.padding(relleno).fillMaxSize().padding(horizontal = 8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    borrador.aviso?.let { Text("⚠️ $it", color = Color(0xFFE65100), style = MaterialTheme.typography.bodySmall) }
                    OutlinedTextField(tienda, { tienda = it }, Modifier.fillMaxWidth(), label = { Text("Tienda") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(fecha, { fecha = it }, Modifier.weight(1f), label = { Text("Fecha (AAAA-MM-DD)") }, singleLine = true)
                        OutlinedTextField(total, { total = it }, Modifier.weight(1f), label = { Text("Total del ticket") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                    val t = aNumero(total)
                    Text(when {
                        t == null -> "Suma de las líneas: ${euros(actual.suma)}"
                        actual.cuadra -> "✅ La suma de las líneas cuadra con el total (${euros(actual.suma)})"
                        else -> "⚠️ Las líneas suman ${euros(actual.suma)} y el total es ${euros(t)}: falta o sobra algo"
                    }, fontWeight = FontWeight.Bold)
                    Text("Revisa sobre todo el «Producto»: es lo que agrupa las estadísticas y se cruza con la lista. " +
                        "Lo que corrijas se aprende para los próximos tickets de esta tienda.",
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
            itemsIndexed(lineas) { i, l ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(l.texto + if (l.aprendida) "  ✓ aprendido" else "", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            IconButton(onClick = { lineas.removeAt(i) }) { Icon(Icons.Filled.Delete, "Quitar línea") }
                        }
                        OutlinedTextField(l.generico, { lineas[i] = l.copy(generico = it) }, Modifier.fillMaxWidth(),
                            label = { Text("Producto") }, singleLine = true)
                        OutlinedTextField(l.concreto, { lineas[i] = l.copy(concreto = it) }, Modifier.fillMaxWidth(),
                            label = { Text("Detalle (marca, formato…)") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            var cant by remember(i, l.texto) { mutableStateOf(numero(l.cantidad)) }
                            var imp by remember(i, l.texto) { mutableStateOf("%.2f".format(l.importe).replace('.', ',')) }
                            var dto by remember(i, l.texto) { mutableStateOf(if (l.descuento == 0.0) "" else "%.2f".format(l.descuento).replace('.', ',')) }
                            OutlinedTextField(cant, { cant = it; aNumero(it)?.let { n -> lineas[i] = l.copy(cantidad = n) } },
                                Modifier.weight(1f), label = { Text(l.unidad) }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            OutlinedTextField(imp, { imp = it; aNumero(it)?.let { n -> lineas[i] = l.copy(importe = n) } },
                                Modifier.weight(1f), label = { Text("Importe") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            OutlinedTextField(dto, { dto = it; lineas[i] = l.copy(descuento = aNumero(it) ?: 0.0) },
                                Modifier.weight(1f), label = { Text("Dto.") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        }
                    }
                }
            }
            item {
                TextButton(onClick = { lineas.add(LineaBorrador("(añadida a mano)", "", "", 1.0, "ud", null, 0.0, 0.0)) }) {
                    Icon(Icons.Filled.Add, null); Text("Añadir una línea")
                }
            }
        }
    }
    if (borrar) AlertDialog(onDismissRequest = { borrar = false }, title = { Text("¿Borrar este ticket?") },
        text = { Text("Se quita de las estadísticas en todos los móviles.") },
        confirmButton = { TextButton(onClick = { borrar = false; casa.borrarTicket(borrador.id!!) { nav.atras() } }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { borrar = false }) { Text("Cancelar") } })
}
