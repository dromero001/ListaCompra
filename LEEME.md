# ListaCompra

**App para la compra semanal en familia: convierte la foto de la lista escrita a mano en una lista para marcar,
lleva la cuenta de lo que va al carro en la tienda, lee el ticket con IA y saca estadísticas de precios por producto
y por tienda.**

![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Room](https://img.shields.io/badge/Room-SQLite-3DDC84?logo=android&logoColor=white)
![Python](https://img.shields.io/badge/Python-3.12-3776AB?logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-0.168-009688?logo=fastapi&logoColor=white)
![Tailscale](https://img.shields.io/badge/Red-Tailscale-242424?logo=tailscale&logoColor=white)
![Gemini](https://img.shields.io/badge/IA-Gemini%20%2B%20Claude-8E75B2)

> 🇬🇧 **English:** [README.md](README.md) · Manual de usuario: [docs/MANUAL_USUARIO.md](docs/MANUAL_USUARIO.md)

## El problema

Cada semana la lista se escribe a mano en un papel, la compra se hace en dos o tres supermercados distintos y los
tickets acaban en la basura. Nadie sabe cuánto cuesta de verdad la leche en cada tienda, cuánto gasta la familia por
semana ni si un producto ha subido.

## Qué hace

| | |
|---|---|
| 📷 **Lista desde una foto** | Foto a la lista escrita a mano; la IA la lee (también cantidades como «6 leche», «2 kg naranjas» o «leche x6») y se revisa antes de añadirla. |
| 🗣️ **Expresiones de la familia** | «leche de la mía» es *leche sin lactosa*. Se enseña una vez (y se puede cambiar) y se aplica sola. |
| 🛒 **Modo compra** | **Empezar a comprar**, se elige la tienda y se marcan los artículos con el pulgar; barra de progreso, cantidades parciales (2/6) y lo que falta queda para otra tienda. |
| 🧾 **Ticket desde una foto** | El escáner de documentos recorta el ticket (los largos, en varias fotos que se unen). El servidor lee tienda, fecha, líneas, pesos, descuentos y total, y avisa si las líneas no cuadran. |
| 🧠 **Aprende** | Cada cadena abrevia a su manera («LCH S/LACT SEMI»). Lo que se corrige se aprende por cadena y se aplica en los tickets siguientes. |
| 📊 **Estadísticas** | Totales por tienda, día, semana y producto; histórico de precios de cada producto y la tienda más barata vista. |
| 🔑 **Tu propia clave de IA** | ¿Sin servidor? Se pega una clave gratuita de Gemini en Ajustes (guardada cifrada con el almacén de claves de Android) y el móvil lee las fotos por su cuenta. |
| ❓ **Ayuda en la app** | Guía de bienvenida la primera vez y una pantalla de ayuda con una sección por función. |
| 👨‍👩‍👧 **Compartida en familia** | Varios móviles comparten los mismos datos a través de un pequeño servidor en casa. Funciona sin cobertura en la tienda y se sincroniza después. |

## Capturas

| Inicio | Modo compra | Revisar ticket | Estadísticas |
|---|---|---|---|
| ![](docs/capturas/inicio.png) | ![](docs/capturas/compra.png) | ![](docs/capturas/ticket.png) | ![](docs/capturas/estadisticas.png) |

| Guía de bienvenida | Lista | Histórico de un producto | Ayuda |
|---|---|---|---|
| ![](docs/capturas/guia.png) | ![](docs/capturas/lista.png) | ![](docs/capturas/producto.png) | ![](docs/capturas/ayuda.png) |

<sub>Capturas de la variante `demo`: tiendas y datos inventados.</sub>

## Arquitectura

```mermaid
flowchart LR
    subgraph Movil["📱 App Android (cada miembro de la familia)"]
        UI["Interfaz Jetpack Compose"] --> VM["ViewModel (Casa)"]
        VM --> DB[("Room / SQLite<br/>copia local completa")]
        VM --> OCR["ML Kit<br/>reconocimiento de texto<br/>(respaldo sin conexión)"]
        WM["WorkManager<br/>sincroniza cada 15 min<br/>y tras cada cambio"] --> DB
    end
    subgraph Casa["🏠 PC de casa"]
        API["Servidor FastAPI<br/>:8742"] --> SQL[("SQLite<br/>registros + copias diarias")]
        API --> IA{"Lectura de fotos"}
        IA -->|primero| Gemini["Gemini<br/>(cuota gratuita)"]
        IA -->|respaldo| Claude["Claude<br/>(tope de gasto diario)"]
    end
    WM <-->|"Tailscale (WireGuard)<br/>nombre fijo con MagicDNS"| API
    VM -->|"foto de la lista / del ticket"| API
```

- **Primero sin conexión.** Cada móvil guarda todos los datos en Room. ¿No hay cobertura en el súper? No pasa nada: los
  cambios quedan *pendientes* y se suben después.
- **Sincronización sencilla y sin esquema.** El servidor guarda registros genéricos `(tipo, id, json, actualizado,
  borrado, seq)`. El móvil manda sus cambios pendientes y el último `seq` que conoce, y recibe todo lo posterior. Los
  conflictos se resuelven con *gana el último cambio* según `actualizado`; los borrados se marcan para que lleguen a
  todos los móviles.
- **Nada expuesto a internet.** El servidor solo escucha en la interfaz de Tailscale (regla del cortafuegos): los
  móviles llegan por un nombre fijo aunque cambie la IP de casa.
- **Emparejamiento con QR.** El servidor genera un QR de un solo uso (válido 7 días); al escanearlo, el móvil obtiene
  su propio token. También se puede leer desde una imagen de la galería si no hay otra pantalla.
- **Cada clave de IA en su sitio.** Con el servidor de casa, las claves se quedan en el PC: los móviles solo mandan la
  foto, y el servidor prueba primero con Gemini (cuota gratuita) y, si falla, con Claude con su propio presupuesto
  diario. Sin servidor, tu propia clave se queda cifrada en el móvil (almacén de claves de Android), sin
  sincronizarse ni ir a las copias de seguridad.
- **Salida estructurada.** Los dos modelos responden con un esquema JSON fijo (`responseSchema` en Gemini,
  `json_schema` en Claude), generado a partir de una única definición.

Más detalle en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) y los requisitos en
[docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) (en inglés).

## Tecnologías

- **Android:** Kotlin 2.4, Jetpack Compose (Material 3), Room + KSP, WorkManager, ML Kit (escáner de documentos,
  lector de QR y códigos, reconocimiento de texto), corrutinas/Flow. AGP 9.5, compileSdk 37, minSdk 26.
- **Servidor:** Python 3.12, FastAPI + Uvicorn, SQLite (WAL), Pillow, `qrcode`, API REST de Google Gemini, SDK de
  Anthropic.
- **Infraestructura:** Tailscale (red WireGuard, MagicDNS), tarea programada de Windows, cortafuegos limitado a la
  interfaz de Tailscale, copias diarias de SQLite.

## Estructura del proyecto

```
app/src/main/java/es/listacompra/
├── datos/          Entidades de Room (con campos de sincronización) y DAO
├── logica/         Kotlin puro: normalizar textos, expresiones, cantidades, alias de tickets,
│                   cruce ticket ↔ lista, lectura del ticket sin conexión, estadísticas
├── red/            Cliente HTTP del servidor de casa y tarea de sincronización
├── Casa.kt         ViewModel con todas las acciones del usuario
├── Camara.kt       Escáner de documentos, OCR de ML Kit, lectura de QR
└── Pantalla*.kt    Pantallas Compose (inicio, lista, modo compra, revisar, datos, ajustes)
app/src/test/       Pruebas unitarias de la lógica
servidor/
├── almacen.py      SQLite: registros, sincronización, móviles e invitaciones de un solo uso
├── lectura.py      Lectura de fotos con Gemini → Claude, esquemas JSON, tope de gasto
├── servidor.py     API FastAPI, emparejamiento con QR, copias diarias
├── pruebas/        Pruebas con pytest
└── desplegar.ps1   Instala o actualiza el servidor en el PC de casa
docs/               Manual de usuario, requisitos, arquitectura, diseño inicial
```

## Compilar y ejecutar

**App Android**

```bash
./gradlew testDebugUnitTest assembleRelease
```

La APK de release se firma con una clave privada que está fuera del repositorio (`keystore/`, ignorada por git), para
que cada versión nueva se instale encima de la anterior sin perder datos.

**Servidor**

```bash
cd servidor
python -m venv .venv && .venv/Scripts/pip install -r requisitos.txt
.venv/Scripts/python -m pytest -q pruebas                  # pruebas
.venv/Scripts/python servidor.py                           # escucha en :8742
.venv/Scripts/python servidor.py --invitar "Móvil de X"    # QR de emparejamiento de un solo uso
```

La configuración (claves de IA, carpeta de datos, envío del QR por Telegram) está en
[servidor/README.md](servidor/README.md).

## Pruebas

- **App:** pruebas unitarias de la lógica (expresiones, cantidades escritas a mano, alias de tickets por cadena, cruce
  de líneas del ticket con la lista, lectura del ticket sin conexión y estadísticas).
- **Servidor:** pytest para el emparejamiento (invitaciones de un solo uso y que caducan), la autorización, la
  sincronización entre dos móviles con «gana el último» y borrados, el respaldo de la IA (Gemini → Claude), la
  conversión del esquema para Gemini, el tope de gasto y las copias.
- **Prueba real de la IA:** un ticket de supermercado generado se lee bien con los dos proveedores (pesos, descuento
  de la 2.ª unidad, total que cuadra), en unos 3 s con Gemini.

## Hoja de ruta

- [x] Fase 1 — lista desde foto, modo compra, ticket desde foto, histórico por producto, totales, sincronización.
- [x] 0.2 — inicio con opciones, barra de navegación, «Empezar a comprar», emparejar con un QR de la galería.
- [ ] Fase 2 — gráficas semanales, avisos de subidas de precio, tienda más barata por producto de un vistazo.
- [ ] Fase 3 — orden por pasillos aprendido en cada tienda, sugerencias («sueles comprar huevos cada 10 días»),
      presupuesto semanal, tickets digitales del correo, códigos de barras con Open Food Facts.

## Licencia y créditos

- Código con [licencia MIT](LICENSE) © 2026 David Romero.
- Icono de la app: carrito de la compra de [Material Icons](https://fonts.google.com/icons) de Google
  ([licencia Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0)), adaptado.
- Las librerías se usan con sus propias licencias (AndroidX, ML Kit, FastAPI, Pillow, `qrcode`, SDK de Anthropic…).

## Marcas

Los nombres de cadenas de supermercados que aparecen en la app (por ejemplo, como sugerencias de un toque o para
reconocer la cadena en un ticket) se usan solo de forma descriptiva y pertenecen a sus propietarios. Kotlin, Jetpack
Compose, Python, FastAPI, Tailscale, Gemini y Claude son marcas de sus respectivos propietarios. Este es un proyecto
personal sin relación con ninguno de ellos, ni patrocinado ni respaldado por ellos.

## Autor

**David Romero** — [github.com/dromero001](https://github.com/dromero001)

Hecho con la ayuda de Claude (Anthropic) como compañero de programación.
