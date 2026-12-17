# ListaCompra

App Android para la compra semanal en tienda física: la lista sale de una **foto de la lista escrita a mano**, en la
tienda se va **marcando lo que ya está en el carro** y, con la **foto de cada ticket**, se guarda dónde y a cuánto se
compró cada producto para sacar **estadísticas** por tienda, día, semana y producto.

## Decisiones (16/12/2026)

- **Compartida en familia**: la lista se sincroniza entre varios móviles en tiempo real.
- **Lectura de fotos, las dos vías**: tickets con el OCR del móvil (ML Kit, sin internet) y la IA en la nube
  (Claude o Gemini, con la clave del usuario) para la lista manuscrita y para los tickets que el OCR no lea bien.
- **Tiendas de partida**: Eroski, Mercadona, Lidl, BM Supermercados y Aldi. Se pueden añadir más: cualquier ticket de
  una tienda nueva crea la tienda.
- Primero solo **compra presencial**.

## Cómo funciona

1. **Antes de ir**: foto de la lista manuscrita → lista editable.
   - Cada línea es lo que se necesita («leche»). La **cantidad es opcional**: si viene apuntada se lee («6 leche»,
     «leche x6», «2 kg naranjas», «docena de huevos») y en la tienda se marca de golpe o poco a poco (2/6, 4/6…).
   - **Expresiones propias editables**: «leche de la mía» → «Leche sin lactosa». Se puede cambiar solo esta vez o
     recordarlo siempre (pantalla «Mis expresiones»).
2. **En la tienda**: se marca lo que va al carro. Funciona sin cobertura. Una lista vale para **varias tiendas**: lo
   que no se coge en una queda pendiente para la siguiente.
3. **Después**: foto de cada ticket (uno por tienda) → tienda, fecha, líneas, cantidades, peso, precio y descuentos.
   - La cantidad real **siempre sale del ticket**; si había cantidad apuntada se compara («apuntaste 6, compraste 8»).
   - Cada línea del ticket se cruza con la lista; lo comprado fuera de la lista también se guarda.
4. **Histórico**: cada producto muestra tienda, fecha y precio de cada compra.

## Productos: dos niveles

- **Genérico** («Leche»): lo que se escribe en la lista; estadísticas del tipo «cuánto gasto en leche al mes».
- **Concreto** («Leche sin lactosa semidesnatada 1 L»): sale del ticket; comparación de precio entre tiendas.
- Cada genérico puede tener **«mi preferida»**.
- Los nombres abreviados de cada ticket («LCH SEMI H 1L») se asocian al producto concreto con la IA y la confirmación
  del usuario las primeras veces; la app lo aprende y después lo reconoce sola.
- Unidad de compra (brick, kg, paquete, docena) aparte, para comparar el precio por kilo, litro o unidad.

## Estadísticas

Totales por tienda, por día, por semana y por producto; evolución del precio de cada producto en cada tienda; dónde
sale más barato; avisos de subidas.

## Ideas de otras apps (por fases)

Sacadas de KitchenOwl, Grocy, Pricey, TaxHacker, superslurp y Open Prices (Open Food Facts):

- Orden de la lista **por pasillos** de cada tienda, aprendido del orden en que se marca.
- Precio por kilo/litro; «¿dónde me sale más barato?»; aviso de subidas.
- Sugerencias («sueles comprar huevos cada 10 días»).
- Presupuesto semanal y gasto por categorías.
- Importar el ticket digital del correo (Mercadona y otros en PDF).
- Código de barras con datos de Open Food Facts.
- Pantalla para corregir lo que la lectura haya leído mal antes de guardarlo.

## Instalar en un móvil de la familia

1. Instalar **Tailscale** (Google Play) y entrar con la cuenta de la familia: el móvil queda en la misma red privada
   que el PC de casa, donde está el servidor.
2. Instalar la APK de ListaCompra.
3. En la app: ⋮ → **Ajustes y servidor** → poner el nombre del móvil → **Escanear QR del servidor** (el QR llega por
   Telegram; cada QR sirve una vez).

Sin conexión al servidor la app sigue funcionando: lo hecho se sube solo al volver a conectar.

## Fases

1. Lista desde foto, marcar en tienda, ticket desde foto, histórico por producto, totales por tienda y día,
   sincronización en familia.
2. Estadísticas semanales, gráficas, el más barato, avisos de subidas.
3. Pasillos, sugerencias, presupuesto, tickets del correo, código de barras.
