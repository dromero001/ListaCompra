package es.listacompra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import es.listacompra.logica.Propuesta
import es.listacompra.red.Sincronizador

/** Las pantallas de la app (una pila sencilla: «atrás» vuelve a la anterior). */
sealed class Pantalla {
    data object Inicio : Pantalla()
    data object Compra : Pantalla()
    data object Lista : Pantalla()
    data class RevisarLista(val propuestas: List<Propuesta>) : Pantalla()
    data class RevisarTicket(val borrador: TicketBorrador) : Pantalla()
    data object Tickets : Pantalla()
    data object Productos : Pantalla()
    data class Producto(val id: String) : Pantalla()
    data object Estadisticas : Pantalla()
    data object Expresiones : Pantalla()
    data object Ajustes : Pantalla()
    data object Ayuda : Pantalla()
}

class Navegacion {
    val pila = mutableStateListOf<Pantalla>(Pantalla.Inicio)
    val actual: Pantalla get() = pila.last()
    fun ir(p: Pantalla) { pila.add(p) }
    fun atras(): Boolean = if (pila.size > 1) { pila.removeAt(pila.size - 1); true } else false
    fun cambiar(p: Pantalla) { pila.removeAt(pila.size - 1); pila.add(p) }
    /** Las pestañas de la barra de abajo: siempre encima de Inicio. */
    fun pestana(p: Pantalla) { pila.clear(); pila.add(Pantalla.Inicio); if (p != Pantalla.Inicio) pila.add(p) }
}

class MainActivity : ComponentActivity() {
    private val casa: Casa by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF2E7D32), secondary = Color(0xFFEF6C00), primaryContainer = Color(0xFFC8E6C9), surface = Color(0xFFFBFDF8), background = Color(0xFFFBFDF8))) {
                App(casa)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Sincronizador.programar(this)
    }
}

@Composable
fun App(casa: Casa) {
    val nav = remember { Navegacion() }
    val contexto = androidx.compose.ui.platform.LocalContext.current
    var guia by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(!bienvenidaVista(contexto)) }
    BackHandler(enabled = nav.pila.size > 1) { nav.atras() }
    if (guia) GuiaDeBienvenida { marcarBienvenidaVista(contexto); guia = false }
    when (val p = nav.actual) {
        Pantalla.Inicio -> PantallaInicio(casa, nav)
        Pantalla.Compra -> PantallaCompra(casa, nav)
        Pantalla.Lista -> PantallaLista(casa, nav)
        is Pantalla.RevisarLista -> PantallaRevisarLista(casa, nav, p.propuestas)
        is Pantalla.RevisarTicket -> PantallaRevisarTicket(casa, nav, p.borrador)
        Pantalla.Tickets -> PantallaTickets(casa, nav)
        Pantalla.Productos -> PantallaProductos(casa, nav)
        is Pantalla.Producto -> PantallaProducto(casa, nav, p.id)
        Pantalla.Estadisticas -> PantallaEstadisticas(casa, nav)
        Pantalla.Expresiones -> PantallaExpresiones(casa, nav)
        Pantalla.Ajustes -> PantallaAjustes(casa, nav)
        Pantalla.Ayuda -> PantallaAyuda(casa, nav)
    }
}
