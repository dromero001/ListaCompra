package es.listacompra.red

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import es.listacompra.datos.Almacen
import es.listacompra.datos.BaseDatos
import es.listacompra.datos.Json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Sube lo pendiente de este móvil y baja lo que han cambiado los demás. Gana el cambio más reciente
 * (`actualizado`); lo que este móvil cambió después de lo que llega no se pisa.
 */
class Sincronizador(private val almacen: Almacen, private val ajustes: Ajustes, private val servidor: Servidor = Servidor(ajustes)) {

    data class Resultado(val subidos: Int, val bajados: Int)

    suspend fun sincronizar(): Resultado = cerrojo.withLock {
        val enviados = mutableListOf<Triple<String, String, Long>>()
        val cambios = JSONArray()
        fun anadir(tipo: String, id: String, datos: JSONObject, actualizado: Long, borrado: Boolean) {
            cambios.put(JSONObject().put("tipo", tipo).put("id", id).put("datos", datos)
                .put("actualizado", actualizado).put("borrado", borrado))
            enviados.add(Triple(tipo, id, actualizado))
        }
        almacen.tiendasPendientes().forEach { anadir("tienda", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.productosPendientes().forEach { anadir("producto", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.expresionesPendientes().forEach { anadir("expresion", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.listasPendientes().forEach { anadir("lista", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.articulosPendientes().forEach { anadir("articulo", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.ticketsPendientes().forEach { anadir("ticket", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.lineasPendientes().forEach { anadir("linea", it.id, Json.de(it), it.actualizado, it.borrado) }
        almacen.aliasPendientes().forEach { anadir("alias", it.id, Json.de(it), it.actualizado, it.borrado) }

        val respuesta = servidor.sync(ajustes.seq, cambios)
        val llegan = respuesta.getJSONArray("cambios")
        var bajados = 0
        for (i in 0 until llegan.length()) {
            val c = llegan.getJSONObject(i)
            if (aplicar(c.getString("tipo"), c.getString("id"), c.getJSONObject("datos"), c.getLong("actualizado"),
                    c.optBoolean("borrado"))) bajados++
        }
        // lo subido deja de estar pendiente si no ha cambiado mientras tanto
        for ((tipo, id, actualizado) in enviados) marcarSubido(tipo, id, actualizado)
        ajustes.seq = respuesta.getLong("seq")
        ajustes.ultimaSync = System.currentTimeMillis()
        ajustes.errorSync = ""
        Resultado(enviados.size, bajados)
    }

    /** true si cambió algo en el móvil. */
    private suspend fun aplicar(tipo: String, id: String, d: JSONObject, act: Long, borrado: Boolean): Boolean {
        val local: Pair<Long, Boolean>? = when (tipo) {
            "tienda" -> almacen.tienda(id)?.let { it.actualizado to it.pendiente }
            "producto" -> almacen.producto(id)?.let { it.actualizado to it.pendiente }
            "expresion" -> almacen.expresion(id)?.let { it.actualizado to it.pendiente }
            "lista" -> almacen.lista(id)?.let { it.actualizado to it.pendiente }
            "articulo" -> almacen.articulo(id)?.let { it.actualizado to it.pendiente }
            "ticket" -> almacen.ticket(id)?.let { it.actualizado to it.pendiente }
            "linea" -> almacen.linea(id)?.let { it.actualizado to it.pendiente }
            "alias" -> almacen.alias(id)?.let { it.actualizado to it.pendiente }
            else -> return false
        }
        if (local != null && (local.first > act || (local.first == act && !local.second))) return false
        when (tipo) {
            "tienda" -> almacen.guardar(Json.tienda(id, d, act, borrado))
            "producto" -> almacen.guardar(Json.producto(id, d, act, borrado))
            "expresion" -> almacen.guardar(Json.expresion(id, d, act, borrado))
            "lista" -> almacen.guardar(Json.lista(id, d, act, borrado))
            "articulo" -> almacen.guardar(Json.articulo(id, d, act, borrado))
            "ticket" -> almacen.guardar(Json.ticket(id, d, act, borrado, almacen.ticket(id)?.foto))
            "linea" -> almacen.guardar(Json.linea(id, d, act, borrado))
            "alias" -> almacen.guardar(Json.alias(id, d, act, borrado))
        }
        return true
    }

    private suspend fun marcarSubido(tipo: String, id: String, actualizado: Long) {
        when (tipo) {
            "tienda" -> almacen.tienda(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "producto" -> almacen.producto(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "expresion" -> almacen.expresion(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "lista" -> almacen.lista(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "articulo" -> almacen.articulo(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "ticket" -> almacen.ticket(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "linea" -> almacen.linea(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
            "alias" -> almacen.alias(id)?.takeIf { it.actualizado == actualizado }?.let { almacen.guardar(it.copy(pendiente = false)) }
        }
    }

    companion object {
        private val cerrojo = Mutex()

        /** Sincroniza en segundo plano en cuanto haya red (tras un cambio) y cada 15 minutos. */
        fun programar(contexto: Context, yaMismo: Boolean = true) {
            val red = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val wm = WorkManager.getInstance(contexto)
            wm.enqueueUniquePeriodicWork("sync_periodica", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TrabajoSync>(15, TimeUnit.MINUTES).setConstraints(red).build())
            if (yaMismo) {
                wm.enqueueUniqueWork("sync_ya", ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<TrabajoSync>().setConstraints(red).build())
            }
        }
    }
}

class TrabajoSync(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val ajustes = Ajustes(applicationContext)
        if (!ajustes.emparejado) return Result.success()
        return try {
            Sincronizador(BaseDatos.de(applicationContext).almacen(), ajustes).sincronizar()
            Result.success()
        } catch (e: Exception) {
            ajustes.errorSync = e.message ?: e.javaClass.simpleName
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
