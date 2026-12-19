package es.listacompra

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import es.listacompra.datos.Alias
import es.listacompra.datos.Articulo
import es.listacompra.datos.BaseDatos
import es.listacompra.datos.Expresion
import es.listacompra.datos.Linea
import es.listacompra.datos.Lista
import es.listacompra.datos.Producto
import es.listacompra.datos.Ticket
import es.listacompra.datos.Tienda
import es.listacompra.datos.ahora
import es.listacompra.logica.cadenaDe
import es.listacompra.logica.cadenaDelTicket
import es.listacompra.logica.Propuesta
import es.listacompra.logica.TicketLeido
import es.listacompra.logica.aliasPara
import es.listacompra.logica.capitalizar
import es.listacompra.logica.clave
import es.listacompra.logica.emparejarConLista
import es.listacompra.logica.leerConRespaldo
import es.listacompra.logica.leerTicketEnElMovil
import es.listacompra.logica.normalizar
import es.listacompra.logica.productoPorNombre
import es.listacompra.logica.proponer
import es.listacompra.red.Ajustes
import es.listacompra.red.Servidor
import es.listacompra.red.Sincronizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Línea del ticket mientras se revisa. */
data class LineaBorrador(
    val texto: String,
    val generico: String,
    val concreto: String,
    val cantidad: Double,
    val unidad: String,
    val precioUnitario: Double?,
    val importe: Double,
    val descuento: Double,
    val aprendida: Boolean = false,
)

data class TicketBorrador(
    val id: String? = null,
    val tienda: String,
    val cadena: String?,
    val fecha: String,
    val hora: String?,
    val total: Double?,
    val lineas: List<LineaBorrador>,
    val leidoCon: String,
    val foto: String?,
    val aviso: String? = null,
) {
    val suma: Double get() = lineas.sumOf { it.importe - it.descuento }
    val cuadra: Boolean get() = total != null && kotlin.math.abs(suma - total) <= 0.05
}

@OptIn(ExperimentalCoroutinesApi::class)
class Casa(app: Application) : AndroidViewModel(app) {
    val almacen = BaseDatos.de(app).almacen()
    val ajustes = Ajustes(app)
    private val servidor = Servidor(ajustes)
    val cofre = es.listacompra.ia.Cofre(app)
    private val lectorIA = es.listacompra.ia.LectorIA(cofre, es.listacompra.ia.gastoEnPreferencias(app))
    val claves = MutableStateFlow(cofre.tiene(es.listacompra.ia.Cofre.GEMINI) to cofre.tiene(es.listacompra.ia.Cofre.CLAUDE))

    fun guardarClave(nombre: String, valor: String?) {
        cofre.guardar(nombre, valor)
        claves.value = cofre.tiene(es.listacompra.ia.Cofre.GEMINI) to cofre.tiene(es.listacompra.ia.Cofre.CLAUDE)
        avisar(if (valor.isNullOrBlank()) "Clave borrada" else "Clave guardada (cifrada en este móvil)")
    }

    /** Lee la foto con el servidor y, si no hay o falla, con la clave propia (ver [leerConRespaldo]). */
    private suspend fun <T> conLaIA(porServidor: suspend () -> T, directa: suspend () -> T): T =
        leerConRespaldo(ajustes.emparejado, lectorIA.configurado, porServidor, directa)

    val mensaje = MutableStateFlow<String?>(null)
    val ocupado = MutableStateFlow<String?>(null)

    val lista: StateFlow<Lista?> = almacen.listaActiva().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val articulos: StateFlow<List<Articulo>> = lista.flatMapLatest { l -> if (l == null) flowOf(emptyList()) else almacen.articulos(l.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val productos = almacen.productos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tiendas = almacen.tiendas().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val expresiones = almacen.expresiones().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tickets = almacen.tickets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val compras = almacen.compras().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pendientes = almacen.cuantosPendientes().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val tiendaActual = MutableStateFlow(ajustes.tiendaActual)

    init {
        viewModelScope.launch {
            if (BuildConfig.DEMO) DatosDemo.sembrar(almacen)  // solo la variante de las capturas
            listaActiva()
        }
        viewModelScope.launch {
            // Tras restaurar una copia o pasar a otro móvil, las claves cifradas no se pueden descifrar: se avisa
            val perdidas = withContext(Dispatchers.IO) { cofre.descartarIlegibles() }
            if (perdidas.isNotEmpty()) {
                claves.value = cofre.tiene(es.listacompra.ia.Cofre.GEMINI) to cofre.tiene(es.listacompra.ia.Cofre.CLAUDE)
                val cuales = perdidas.joinToString(" y ") { if (it == es.listacompra.ia.Cofre.GEMINI) "Gemini" else "Claude" }
                avisar("Tu clave de $cuales no se pudo recuperar en este móvil: vuelve a pegarla en Ajustes → Inteligencia artificial")
            }
        }
        sincronizarLuego()
    }

    private fun sincronizarLuego() = Sincronizador.programar(getApplication())

    fun avisar(texto: String) { mensaje.value = texto }

    private fun tarea(que: String, bloque: suspend () -> Unit) = viewModelScope.launch {
        ocupado.value = que
        try { bloque() } catch (e: Exception) { avisar(e.message ?: e.javaClass.simpleName) } finally { ocupado.value = null }
    }

    // ---------- lista ----------
    suspend fun listaActiva(): Lista = almacen.listaActivaYa() ?: Lista(
        nombre = "Compra del " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM"))).also {
        almacen.guardar(it); sincronizarLuego()
    }

    fun nuevaLista() = tarea("Nueva lista") {
        almacen.listaActivaYa()?.let { almacen.guardar(it.copy(cerrada = true, actualizado = ahora(), pendiente = true)) }
        listaActiva()
    }

    suspend fun obtenerProducto(nombre: String): Producto? {
        val limpio = capitalizar(nombre)
        if (limpio.isBlank()) return null
        return productoPorNombre(limpio, almacen.productosYa()) ?: Producto(nombre = limpio).also { almacen.guardar(it) }
    }

    suspend fun propuestaDe(texto: String) = proponer(texto, almacen.expresionesYa(), almacen.productosYa())

    fun anadir(propuestas: List<Propuesta>) = tarea("Añadiendo") {
        val l = listaActiva()
        var orden = almacen.ultimoOrden(l.id)
        for (p in propuestas) {
            val producto = p.productoId?.let { almacen.producto(it) } ?: obtenerProducto(p.nombre)
            almacen.guardar(Articulo(listaId = l.id, texto = p.texto, productoId = producto?.id, detalle = p.detalle,
                cantidad = p.cantidad, unidad = p.unidad, orden = ++orden))
        }
        sincronizarLuego()
    }

    fun anadirTexto(texto: String) {
        if (texto.isBlank()) return
        viewModelScope.launch { anadir(listOf(propuestaDe(texto.trim()))) }
    }

    fun marcar(a: Articulo, comprado: Boolean) = viewModelScope.launch {
        almacen.guardar(a.copy(comprado = comprado, cogido = if (comprado) (a.cantidad ?: 1.0).coerceAtLeast(a.cogido) else 0.0,
            tiendaId = if (comprado) tiendaActual.value.ifEmpty { null } ?: a.tiendaId else null,
            marcadoEn = if (comprado) ahora() else null, actualizado = ahora(), pendiente = true))
        sincronizarLuego()
    }

    /** +1 / −1 de lo que va en el carro cuando la cantidad está apuntada. */
    fun sumar(a: Articulo, delta: Double) = viewModelScope.launch {
        val cogido = (a.cogido + delta).coerceAtLeast(0.0)
        val completo = a.cantidad != null && cogido >= a.cantidad
        almacen.guardar(a.copy(cogido = cogido, comprado = completo,
            tiendaId = if (cogido > 0) tiendaActual.value.ifEmpty { null } ?: a.tiendaId else null,
            marcadoEn = if (completo) ahora() else a.marcadoEn, actualizado = ahora(), pendiente = true))
        sincronizarLuego()
    }

    fun guardarArticulo(a: Articulo, texto: String, nombre: String, detalle: String?, cantidad: Double?, unidad: String?,
                        recordar: Boolean) = tarea("Guardando") {
        val producto = obtenerProducto(nombre)
        almacen.guardar(a.copy(texto = texto.trim(), productoId = producto?.id, detalle = detalle?.trim()?.ifEmpty { null },
            cantidad = cantidad, unidad = unidad?.ifBlank { null }, actualizado = ahora(), pendiente = true))
        if (recordar && producto != null) {
            recordarExpresion(texto, producto.id, detalle)
        }
        sincronizarLuego()
    }

    private suspend fun recordarExpresion(texto: String, productoId: String, detalle: String?) {
        val t = normalizar(es.listacompra.logica.separarCantidad(texto).first)
        if (t.isEmpty()) return
        val existente = almacen.expresionesYa().firstOrNull { normalizar(it.texto) == t }
        almacen.guardar((existente ?: Expresion(texto = t, productoId = productoId)).copy(
            productoId = productoId, detalle = detalle?.trim()?.ifEmpty { null }, actualizado = ahora(), pendiente = true))
    }

    fun borrarArticulo(a: Articulo) = viewModelScope.launch {
        almacen.guardar(a.copy(borrado = true, actualizado = ahora(), pendiente = true)); sincronizarLuego()
    }

    fun elegirTienda(id: String) { ajustes.tiendaActual = id; tiendaActual.value = id }

    fun crearTienda(nombre: String) = tarea("Guardando") {
        val t = buscarTienda(nombre, null) ?: Tienda(nombre = capitalizar(nombre), cadena = cadenaDe(nombre)).also { almacen.guardar(it) }
        elegirTienda(t.id); sincronizarLuego()
    }

    private suspend fun buscarTienda(nombre: String, cadena: String?): Tienda? {
        val ts = almacen.tiendasYa()
        return ts.firstOrNull { normalizar(it.nombre) == normalizar(nombre) }
            ?: if (cadena != null) ts.filter { normalizar(it.cadena) == normalizar(cadena) }.singleOrNull() else null
    }

    // ---------- expresiones ----------
    fun guardarExpresion(e: Expresion?, texto: String, nombre: String, detalle: String?) = tarea("Guardando") {
        val producto = obtenerProducto(nombre) ?: return@tarea
        if (e == null) recordarExpresion(texto, producto.id, detalle)
        else almacen.guardar(e.copy(texto = normalizar(texto), productoId = producto.id,
            detalle = detalle?.trim()?.ifEmpty { null }, actualizado = ahora(), pendiente = true))
        sincronizarLuego()
    }

    fun borrarExpresion(e: Expresion) = viewModelScope.launch {
        almacen.guardar(e.copy(borrado = true, actualizado = ahora(), pendiente = true)); sincronizarLuego()
    }

    fun guardarPreferido(p: Producto, preferido: String?) = viewModelScope.launch {
        almacen.guardar(p.copy(preferido = preferido?.trim()?.ifEmpty { null }, actualizado = ahora(), pendiente = true))
        sincronizarLuego()
    }

    // ---------- fotos ----------
    /** JPEG con el lado mayor ≤ 2000 px (lo que se manda al servidor y se guarda). */
    suspend fun fotoReducida(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opciones) }
        var muestra = 1
        while (maxOf(opciones.outWidth, opciones.outHeight) / (muestra * 2) >= 2000) muestra *= 2
        val bitmap = app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra })
        } ?: error("No se pudo abrir la foto")
        val escala = 2000f / maxOf(bitmap.width, bitmap.height)
        val final = if (escala < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * escala).toInt(), (bitmap.height * escala).toInt(), true) else bitmap
        ByteArrayOutputStream().use { s -> final.compress(Bitmap.CompressFormat.JPEG, 85, s); s.toByteArray() }
    }

    /** Lee la foto de la lista con el servidor y devuelve lo que se propone apuntar (con las expresiones propias). */
    fun leerFotoDeLista(uri: Uri, alTerminar: (List<Propuesta>) -> Unit) = tarea("Leyendo la lista…") {
        val foto = fotoReducida(uri)
        val ps = almacen.productosYa()
        val leidos = conLaIA({ servidor.leerLista(foto) }, { lectorIA.leerLista(foto, ps.map { it.nombre }) })
        val ex = almacen.expresionesYa()
        alTerminar(leidos.map { proponer(it.texto, ex, ps, it.nombre, it.cantidad, it.unidad, it.nota) })
    }

    /** Lee el ticket: con el servidor (IA) y, si no se llega a él, con el texto que saca el móvil. */
    fun leerFotoDeTicket(uri: Uri, textoDelMovil: suspend (Uri) -> String, alTerminar: (TicketBorrador) -> Unit) = tarea("Leyendo el ticket…") {
        val foto = fotoReducida(uri)
        val destino = File(getApplication<Application>().filesDir, "tickets").apply { mkdirs() }
            .resolve("ticket_${System.currentTimeMillis()}.jpg")
        destino.writeBytes(foto)
        val texto = runCatching { textoDelMovil(uri) }.getOrDefault("")
        var aviso: String? = null
        val conocidos = almacen.productosYa().map { it.nombre }
        val leido = try {
            conLaIA({ servidor.leerTicket(foto, texto) }, { lectorIA.leerTicket(foto, conocidos, texto) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            aviso = "Leído en el móvil, sin IA (${e.message}). Revísalo bien."
            leerTicketEnElMovil(texto)
        }
        alTerminar(borrador(leido, destino.absolutePath, aviso))
    }

    private suspend fun borrador(t: TicketLeido, foto: String?, aviso: String?): TicketBorrador {
        val alias = almacen.aliasYa()
        val productos = almacen.productosYa().associateBy { it.id }
        val cadena = cadenaDelTicket(t.cadena, t.tienda)
        return TicketBorrador(
            tienda = t.tienda, cadena = cadena, fecha = t.fecha ?: LocalDate.now().toString(), hora = t.hora, total = t.total,
            lineas = t.lineas.map { l ->
                val a = aliasPara(cadena ?: t.tienda, l.texto, alias)
                val p = a?.let { productos[it.productoId] }
                LineaBorrador(l.texto, p?.nombre ?: l.generico.orEmpty(), a?.concreto ?: l.concreto.orEmpty(), l.cantidad,
                    l.unidad, l.precioUnitario, l.importe, l.descuento, aprendida = p != null)
            },
            leidoCon = t.leidoCon, foto = foto, aviso = aviso)
    }

    fun guardarTicket(b: TicketBorrador, alTerminar: () -> Unit) = tarea("Guardando el ticket") {
        val cadenaLeida = cadenaDelTicket(b.cadena, b.tienda)
        val tienda = buscarTienda(b.tienda, cadenaLeida)
            ?: Tienda(nombre = capitalizar(b.tienda), cadena = cadenaLeida).also { almacen.guardar(it) }
        val lista = almacen.listaActivaYa()
        val anterior = b.id?.let { almacen.ticket(it) }
        val ticket = (anterior ?: Ticket(tiendaId = tienda.id, fecha = b.fecha)).copy(tiendaId = tienda.id, fecha = b.fecha,
            hora = b.hora, total = b.total, listaId = anterior?.listaId ?: lista?.id, leidoCon = b.leidoCon,
            foto = b.foto ?: anterior?.foto, actualizado = ahora(), pendiente = true)
        almacen.guardar(ticket)
        // si se está corrigiendo un ticket, sus líneas anteriores se borran y se guardan las nuevas
        anterior?.let { almacen.lineas(it.id).forEach { l -> almacen.guardar(l.copy(borrado = true, actualizado = ahora(), pendiente = true)) } }
        val cadena = tienda.cadena ?: tienda.nombre
        val alias = almacen.aliasYa()
        val lineas = b.lineas.map { l ->
            val producto = if (l.generico.isNotBlank()) obtenerProducto(l.generico) else null
            if (producto != null) {
                val previo = alias.firstOrNull { normalizar(it.cadena) == normalizar(cadena) && normalizar(it.texto) == normalizar(l.texto) }
                if (previo == null || previo.productoId != producto.id || previo.concreto != l.concreto.ifBlank { null }) {
                    almacen.guardar((previo ?: Alias(cadena = cadena, texto = l.texto, productoId = producto.id)).copy(
                        productoId = producto.id, concreto = l.concreto.ifBlank { null }, actualizado = ahora(), pendiente = true))
                }
            }
            Linea(ticketId = ticket.id, texto = l.texto, productoId = producto?.id, concreto = l.concreto.ifBlank { null },
                cantidad = l.cantidad, unidad = l.unidad, precioUnitario = l.precioUnitario, importe = l.importe, descuento = l.descuento)
        }
        // lo comprado se marca en la lista activa
        val enLista = if (lista != null) emparejarConLista(lineas, almacen.articulosYa(lista.id), almacen.productosYa()) else emptyMap()
        for (l in lineas) {
            val articuloId = enLista[l.id]
            almacen.guardar(l.copy(articuloId = articuloId))
            if (articuloId != null) {
                almacen.articulo(articuloId)?.let { a ->
                    almacen.guardar(a.copy(comprado = true, cogido = maxOf(a.cogido, a.cantidad ?: 1.0),
                        tiendaId = a.tiendaId ?: tienda.id, marcadoEn = a.marcadoEn ?: ahora(), actualizado = ahora(), pendiente = true))
                }
            }
        }
        sincronizarLuego()
        avisar("Ticket guardado: ${lineas.size} productos" + if (enLista.isNotEmpty()) ", ${enLista.size} marcados en la lista" else "")
        alTerminar()
    }

    suspend fun borradorDe(ticket: Ticket): TicketBorrador {
        val tienda = almacen.tienda(ticket.tiendaId)
        val productos = almacen.productosYa().associateBy { it.id }
        return TicketBorrador(ticket.id, tienda?.nombre ?: "?", tienda?.cadena, ticket.fecha, ticket.hora, ticket.total,
            almacen.lineas(ticket.id).map { l ->
                LineaBorrador(l.texto, l.productoId?.let { productos[it]?.nombre }.orEmpty(), l.concreto.orEmpty(), l.cantidad,
                    l.unidad, l.precioUnitario, l.importe, l.descuento)
            }, ticket.leidoCon, ticket.foto)
    }

    fun borrarTicket(id: String, alTerminar: () -> Unit) = tarea("Borrando") {
        almacen.ticket(id)?.let { t ->
            almacen.guardar(t.copy(borrado = true, actualizado = ahora(), pendiente = true))
            almacen.lineas(t.id).forEach { almacen.guardar(it.copy(borrado = true, actualizado = ahora(), pendiente = true)) }
        }
        sincronizarLuego(); alTerminar()
    }

    // ---------- servidor ----------
    fun emparejar(qr: String, nombre: String) = tarea("Emparejando…") {
        servidor.emparejar(qr, nombre)
        sincronizarAhora()
    }

    fun sincronizarAhora() = tarea("Sincronizando…") {
        val r = Sincronizador(almacen, ajustes, servidor).sincronizar()
        avisar("Sincronizado: ${r.subidos} subidos, ${r.bajados} recibidos")
    }

    fun nombresDeProductos(): Map<String, String> = productos.value.associate { it.id to it.nombre }

    fun clavesIguales(a: String, b: String) = clave(a) == clave(b)
}
