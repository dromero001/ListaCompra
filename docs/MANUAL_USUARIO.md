# Manual de usuario de ListaCompra

ListaCompra sirve para hacer la compra semanal en familia: se hace una foto a la lista escrita a mano, en la tienda
se va marcando lo que va al carro y, al pagar, se hace una foto al ticket. Con los tickets, la app sabe cuánto cuesta
cada producto en cada tienda y cuánto se gasta cada semana.

Versión del manual: **0.3** (diciembre de 2026).

---

## 1. Instalación

### 1.1. Lo que necesita cada móvil

- Android 8 o superior, con Google Play (la app usa el escáner de documentos de Google).
- **Tailscale** (gratis en Google Play), con la cuenta de la familia. Es la red privada que une los móviles con el
  ordenador de casa, donde se guardan los datos de todos.

### 1.2. Instalar la app

1. Abre la APK de ListaCompra que te han mandado y toca **Instalar**.
2. Si Android pide permiso para «instalar aplicaciones desconocidas», dalo para esa app (Telegram, Mis archivos…).
3. Si se queda en «Instalando…» para siempre: Ajustes → Aplicaciones → mostrar las del sistema →
   **Instalador de paquetes** → Almacenamiento → Borrar caché y datos, y vuelve a intentarlo. Si sigue igual, se puede
   instalar desde el ordenador por cable USB.

### 1.3. Leer fotos con IA: tu clave de Gemini

La primera vez que abras la app verás una guía rápida (se puede volver a ver en **Ayuda**).

Para que la app lea las fotos de la lista y de los tickets hace falta IA. Si no vas a usar el servidor de casa:

1. Entra en **aistudio.google.com** con tu cuenta de Google → **Get API key** → **Create API key** y cópiala.
2. En ListaCompra: **Ajustes** → **Inteligencia artificial** → pega la clave en **Clave de Gemini** → **Guardar**.
3. Opcional: una clave de **Claude** (de pago, console.anthropic.com) se usa de respaldo si Gemini falla, con un tope
   de gasto de 1 $ al día en cada móvil (al día siguiente se puede volver a usar).

Las claves se guardan **cifradas** en el móvil y solo se envían a Google o Anthropic junto con la foto. Sin ninguna
clave ni servidor, la lista se puede escribir a mano y el ticket se lee en el propio móvil, con menos precisión.

Las claves **no viajan** en las copias de seguridad de Android ni al pasar los datos a un móvil nuevo (solo se pueden
descifrar en el móvil donde se pegaron). Si al abrir la app ves el aviso «Tu clave de Gemini no se pudo recuperar en
este móvil», vuelve a pegarla en **Ajustes** → **Inteligencia artificial**.

### 1.4. Emparejar el móvil con el servidor de casa (opcional, para compartir en familia)

Cada móvil se empareja **una sola vez**:

1. Abre **Tailscale** y comprueba que está **conectado** (icono de la llave arriba).
2. Pide al administrador un **QR de emparejamiento** (llega por Telegram; cada QR vale para un móvil y caduca en 7 días).
3. En ListaCompra: **Ajustes** → escribe el nombre del móvil → **Escanear QR del servidor**.
   - La cámara no puede leer un QR que se está viendo en el mismo móvil. Si solo lo tienes ahí, guárdalo en la galería y
     usa **Emparejar con una foto del QR**.
4. Debe aparecer **✅ Conectado**.

| Mensaje | Qué pasa | Solución |
|---|---|---|
| *Unable to resolve host* | Tailscale está desconectado | Abre Tailscale y conéctalo |
| *Failed to connect* | El ordenador de casa no responde | Comprueba que está encendido |
| *El servidor no reconoce este móvil* | El emparejamiento se ha perdido | Pide otro QR y vuelve a emparejar |

---

## 2. La pantalla de inicio

- **Arriba**: lo que queda por comprar y lo gastado esta semana.
- **Empezar a comprar** (botón naranja): entra en el modo compra.
- **Tarjetas**: Lista de la compra, Foto de la lista, Foto del ticket, Tickets, Productos, Estadísticas, Mis
  expresiones, Ajustes y **Ayuda** (cómo se usa cada cosa; desde ahí también se vuelve a ver la guía de bienvenida).
- **Barra de abajo** (siempre visible): Inicio · Lista · Tickets · Productos · Gastos.

---

## 3. Hacer la lista

### 3.1. Desde una foto de la lista escrita a mano

1. **Foto de la lista** (en Inicio, o el icono de la cámara en la Lista).
2. Encuadra la hoja; el escáner la recorta sola. Si la lista es larga, puedes hacer varias fotos seguidas.
3. Revisa lo leído: cada línea muestra lo escrito (en gris) y cómo se va a apuntar.
   - **Toca una línea** para corregir el producto, el detalle o la cantidad.
   - **Desmarca** las que no quieras.
   - Marca **«Recordar … así siempre»** si es una forma vuestra de decirlo.
4. **Añadir a la lista**.

### 3.2. Escribiendo

Abajo en la Lista: escribe y pulsa enviar. Valen cantidades como `6 leche`, `2 kg naranjas`, `leche x6` o
`tomates (3)`. La cantidad es **opcional**: si no se pone, la que cuenta es la del ticket.

### 3.3. Editar un artículo

**Mantén pulsado** un artículo para cambiar el texto, el producto, el detalle («sin lactosa»), la cantidad o la unidad,
o para **quitarlo**.

### 3.4. Mis expresiones

Son vuestras formas de apuntar las cosas: «**leche de la mía**» → *Leche · sin lactosa*. Se crean marcando «Recordar»
al editar un artículo, o desde **Mis expresiones** (+). Desde ahí se pueden cambiar o borrar.

### 3.5. Lista nueva

Lista → ⋮ → **Empezar lista nueva**. La lista anterior se cierra (sus tickets y precios se quedan en el histórico).

---

## 4. En la tienda: modo compra

1. **Empezar a comprar** y elige la tienda (Eroski, Mercadona, Lidl, BM, Aldi aparecen ya; «Otra tienda» para el
   resto).
2. **Toca cada artículo** al meterlo en el carro. Si tiene cantidad (6 bricks), usa **− / +** para ir sumando.
3. Lo que no encuentres se queda en la lista para otra tienda u otro día.
4. **Terminar compra** → **Foto del ticket** (o «Más tarde»).

Funciona sin cobertura: lo que marques se sube al servidor cuando vuelva la conexión.

---

## 5. El ticket

1. **Foto del ticket** (al terminar la compra, o desde Inicio). Un ticket largo se puede hacer en varias fotos, de
   arriba abajo: se unen solas.
2. La app lee la tienda, la fecha, las líneas, el peso, los descuentos y el total. Arriba verás:
   - ✅ si la suma de las líneas cuadra con el total;
   - ⚠️ si falta o sobra algo.
3. Revisa sobre todo el **Producto** de cada línea: es lo que agrupa las estadísticas y lo que se cruza con la lista.
   Las líneas con «✓ aprendido» ya las conocía de tickets anteriores de esa cadena.
4. **Guardar ticket**. Lo comprado se marca solo en la lista.

Si el móvil no está emparejado o no llega al servidor, lee el ticket con tu clave de IA (Ajustes → Inteligencia
artificial), si la has puesto. Sin servidor ni clave (o si los dos fallan), el móvil lee el ticket por su cuenta, sin
IA y con menos precisión, y avisa para que lo revises con más cuidado.

Para ver o corregir un ticket guardado: **Tickets** → tócalo. Desde ahí también se puede borrar.

---

## 6. Productos e histórico

**Productos** muestra cada producto con lo gastado y su última compra. Al entrar en uno:

- **Mi preferida**: la variante de la familia («sin lactosa»).
- **💡 Más barato visto**: la tienda con el mejor precio por unidad o por kilo.
- El **histórico**: fecha, tienda, cantidad, precio por unidad/kg y descuentos de cada compra.

---

## 7. Estadísticas (Gastos)

Elige el periodo (esta semana, la pasada, este mes o todo) y verás el total y el gasto **por tienda**, **por día**,
**por semana** y **por producto**.

---

## 8. Varios móviles en la familia

Todos ven la misma lista y los mismos tickets. Los cambios se sincronizan al hacerlos y cada 15 minutos; en
**Ajustes** se ve la última sincronización y se puede forzar con **Sincronizar ahora**. Si dos personas cambian lo
mismo a la vez, se queda el cambio más reciente.

---

## 9. Preguntas frecuentes

**¿Se pierde algo si no hay internet en el súper?** No. Todo se guarda en el móvil y se sube después.

**¿Las fotos se guardan?** Las del ticket se quedan en el móvil que las hizo y una copia en el ordenador de casa.

**¿Puedo cambiar de móvil?** Sí: instala la app, conecta Tailscale y empareja con un QR nuevo. Al sincronizar, recibe
todos los datos.

**¿Y si cambiamos el ordenador de casa?** Se instala el servidor en el nuevo, se le da el mismo nombre en Tailscale y
se emparejan de nuevo los móviles con un QR. Cada móvil tiene todos los datos, así que el primero que se conecte se
los sube al servidor nuevo.
