package es.listacompra.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Línea de ticket con su fecha y su tienda (histórico y estadísticas). */
data class Compra(
    val lineaId: String,
    val ticketId: String,
    val productoId: String?,
    val texto: String,
    val concreto: String?,
    val cantidad: Double,
    val unidad: String,
    val precioUnitario: Double?,
    val importe: Double,
    val descuento: Double,
    val fecha: String,
    val tiendaId: String,
    val tiendaNombre: String,
) {
    val pagado: Double get() = importe - descuento
}

@Dao
interface Almacen {
    // ---------- tiendas ----------
    @Upsert suspend fun guardar(t: Tienda)
    @Query("SELECT * FROM tienda WHERE NOT borrado ORDER BY nombre") fun tiendas(): Flow<List<Tienda>>
    @Query("SELECT * FROM tienda WHERE NOT borrado") suspend fun tiendasYa(): List<Tienda>
    @Query("SELECT * FROM tienda WHERE id = :id") suspend fun tienda(id: String): Tienda?

    // ---------- productos ----------
    @Upsert suspend fun guardar(p: Producto)
    @Query("SELECT * FROM producto WHERE NOT borrado ORDER BY nombre COLLATE NOCASE") fun productos(): Flow<List<Producto>>
    @Query("SELECT * FROM producto WHERE NOT borrado") suspend fun productosYa(): List<Producto>
    @Query("SELECT * FROM producto WHERE id = :id") suspend fun producto(id: String): Producto?

    // ---------- expresiones ----------
    @Upsert suspend fun guardar(e: Expresion)
    @Query("SELECT * FROM expresion WHERE NOT borrado ORDER BY texto") fun expresiones(): Flow<List<Expresion>>
    @Query("SELECT * FROM expresion WHERE NOT borrado") suspend fun expresionesYa(): List<Expresion>
    @Query("SELECT * FROM expresion WHERE id = :id") suspend fun expresion(id: String): Expresion?

    // ---------- listas y artículos ----------
    @Upsert suspend fun guardar(l: Lista)
    @Query("SELECT * FROM lista WHERE NOT borrado AND NOT cerrada ORDER BY creada DESC LIMIT 1") fun listaActiva(): Flow<Lista?>
    @Query("SELECT * FROM lista WHERE NOT borrado AND NOT cerrada ORDER BY creada DESC LIMIT 1") suspend fun listaActivaYa(): Lista?
    @Query("SELECT * FROM lista WHERE id = :id") suspend fun lista(id: String): Lista?

    @Upsert suspend fun guardar(a: Articulo)
    @Query("SELECT * FROM articulo WHERE listaId = :listaId AND NOT borrado ORDER BY comprado, orden, texto")
    fun articulos(listaId: String): Flow<List<Articulo>>
    @Query("SELECT * FROM articulo WHERE listaId = :listaId AND NOT borrado") suspend fun articulosYa(listaId: String): List<Articulo>
    @Query("SELECT * FROM articulo WHERE id = :id") suspend fun articulo(id: String): Articulo?
    @Query("SELECT COALESCE(MAX(orden), 0) FROM articulo WHERE listaId = :listaId") suspend fun ultimoOrden(listaId: String): Int

    // ---------- tickets y líneas ----------
    @Upsert suspend fun guardar(t: Ticket)
    @Query("SELECT * FROM ticket WHERE NOT borrado ORDER BY fecha DESC, hora DESC") fun tickets(): Flow<List<Ticket>>
    @Query("SELECT * FROM ticket WHERE id = :id") suspend fun ticket(id: String): Ticket?

    @Upsert suspend fun guardar(l: Linea)
    @Query("SELECT * FROM linea WHERE ticketId = :ticketId AND NOT borrado") suspend fun lineas(ticketId: String): List<Linea>
    @Query("SELECT * FROM linea WHERE id = :id") suspend fun linea(id: String): Linea?

    @Query("""SELECT l.id AS lineaId, l.ticketId, l.productoId, l.texto, l.concreto, l.cantidad, l.unidad,
                     l.precioUnitario, l.importe, l.descuento, t.fecha, t.tiendaId, COALESCE(s.nombre, '?') AS tiendaNombre
              FROM linea l JOIN ticket t ON t.id = l.ticketId LEFT JOIN tienda s ON s.id = t.tiendaId
              WHERE NOT l.borrado AND NOT t.borrado ORDER BY t.fecha DESC, t.hora DESC""")
    fun compras(): Flow<List<Compra>>

    // ---------- alias de los tickets ----------
    @Upsert suspend fun guardar(a: Alias)
    @Query("SELECT * FROM alias WHERE NOT borrado") suspend fun aliasYa(): List<Alias>
    @Query("SELECT * FROM alias WHERE id = :id") suspend fun alias(id: String): Alias?

    // ---------- sincronización ----------
    @Query("SELECT * FROM tienda WHERE pendiente") suspend fun tiendasPendientes(): List<Tienda>
    @Query("SELECT * FROM producto WHERE pendiente") suspend fun productosPendientes(): List<Producto>
    @Query("SELECT * FROM expresion WHERE pendiente") suspend fun expresionesPendientes(): List<Expresion>
    @Query("SELECT * FROM lista WHERE pendiente") suspend fun listasPendientes(): List<Lista>
    @Query("SELECT * FROM articulo WHERE pendiente") suspend fun articulosPendientes(): List<Articulo>
    @Query("SELECT * FROM ticket WHERE pendiente") suspend fun ticketsPendientes(): List<Ticket>
    @Query("SELECT * FROM linea WHERE pendiente") suspend fun lineasPendientes(): List<Linea>
    @Query("SELECT * FROM alias WHERE pendiente") suspend fun aliasPendientes(): List<Alias>

    @Query("""SELECT (SELECT COUNT(*) FROM tienda WHERE pendiente) + (SELECT COUNT(*) FROM producto WHERE pendiente)
              + (SELECT COUNT(*) FROM expresion WHERE pendiente) + (SELECT COUNT(*) FROM lista WHERE pendiente)
              + (SELECT COUNT(*) FROM articulo WHERE pendiente) + (SELECT COUNT(*) FROM ticket WHERE pendiente)
              + (SELECT COUNT(*) FROM linea WHERE pendiente) + (SELECT COUNT(*) FROM alias WHERE pendiente)""")
    fun cuantosPendientes(): Flow<Int>
}

@Database(entities = [Tienda::class, Producto::class, Expresion::class, Lista::class, Articulo::class, Ticket::class,
    Linea::class, Alias::class], version = 1, exportSchema = false)
abstract class BaseDatos : RoomDatabase() {
    abstract fun almacen(): Almacen

    companion object {
        @Volatile private var instancia: BaseDatos? = null
        fun de(contexto: Context): BaseDatos = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(contexto.applicationContext, BaseDatos::class.java, "listacompra.db")
                .build().also { instancia = it }
        }
    }
}
