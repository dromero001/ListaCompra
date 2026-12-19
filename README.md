# ListaCompra

**A family grocery app that turns a photo of a handwritten shopping list into a checklist, tracks what goes into the
cart in the store, reads the receipt with AI and builds price statistics per product and per shop.**

![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Room](https://img.shields.io/badge/Room-SQLite-3DDC84?logo=android&logoColor=white)
![Python](https://img.shields.io/badge/Python-3.12-3776AB?logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-0.168-009688?logo=fastapi&logoColor=white)
![Tailscale](https://img.shields.io/badge/Network-Tailscale-242424?logo=tailscale&logoColor=white)
![Gemini](https://img.shields.io/badge/AI-Gemini%20%2B%20Claude-8E75B2)

> 🇪🇸 **Español:** [LEEME.md](LEEME.md) · Manual de usuario: [docs/MANUAL_USUARIO.md](docs/MANUAL_USUARIO.md).
> The app itself is in Spanish (it is used by a family in Spain).

## The problem

Every week the shopping list is written by hand on paper, the shopping is done in two or three different
supermarkets, and the receipts end up in the bin. Nobody knows how much the milk really costs in each shop, how much
the family spends per week, or whether a product has gone up.

## What it does

| | |
|---|---|
| 📷 **List from a photo** | Photograph the handwritten list; the AI reads it (quantities like «6 leche», «2 kg naranjas» or «leche x6» included) and you review it before adding it. |
| 🗣️ **Family expressions** | «leche de la mía» means *lactose-free milk*. Teach it once (or edit it later) and it is applied automatically. |
| 🛒 **Shopping mode** | Tap **Empezar a comprar**, pick the shop, and tick items with your thumb; progress bar, partial quantities (2/6) and items left for the next shop. |
| 🧾 **Receipt from a photo** | The document scanner crops the receipt (long receipts in several shots are stitched). The server reads shop, date, lines, weights, discounts and total, and warns if the lines don't add up. |
| 🧠 **It learns** | Each shop abbreviates differently («LCH S/LACT SEMI»). Your corrections are learned per chain and applied to the next receipts. |
| 📊 **Statistics** | Totals per shop, day, week and product; price history of every product with the cheapest shop seen. |
| 🔑 **Bring your own AI key** | No server? Paste a free Gemini key in Settings (stored encrypted with the Android Keystore) and the phone reads the photos itself. |
| ❓ **In-app help** | Welcome guide on first launch and a help screen with one section per feature. |
| 👨‍👩‍👧 **Shared by the family** | Several phones share the same data, in real time, through a small server at home. Works offline in the shop and syncs later. |

## Screenshots

| Home | Shopping mode | Receipt review | Statistics |
|---|---|---|---|
| ![](docs/capturas/inicio.png) | ![](docs/capturas/compra.png) | ![](docs/capturas/ticket.png) | ![](docs/capturas/estadisticas.png) |

| Welcome guide | List | Product history | Help |
|---|---|---|---|
| ![](docs/capturas/guia.png) | ![](docs/capturas/lista.png) | ![](docs/capturas/producto.png) | ![](docs/capturas/ayuda.png) |

<sub>Screenshots from the `demo` build: invented shops and data.</sub>

## Architecture

```mermaid
flowchart LR
    subgraph Phone["📱 Android app (each family member)"]
        UI["Jetpack Compose UI"] --> VM["ViewModel (Casa)"]
        VM --> DB[("Room / SQLite<br/>full local copy")]
        VM --> OCR["ML Kit<br/>text recognition<br/>(offline fallback)"]
        WM["WorkManager<br/>sync every 15 min<br/>+ after each change"] --> DB
    end
    subgraph Home["🏠 Home PC"]
        API["FastAPI server<br/>:8742"] --> SQL[("SQLite<br/>records + daily backups")]
        API --> AI{"Photo reading"}
        AI -->|first| Gemini["Gemini<br/>(free tier)"]
        AI -->|fallback| Claude["Claude<br/>(daily spend cap)"]
    end
    WM <-->|"Tailscale (WireGuard)<br/>stable MagicDNS name"| API
    VM -->|"photo of list / receipt"| API
```

- **Offline-first.** Every phone keeps the full data set in Room. The shop has no signal? Nothing breaks: changes
  are marked *pending* and uploaded later.
- **Simple, schema-free sync.** The server stores generic records `(type, id, json, updatedAt, deleted, seq)`. A
  phone sends its pending changes plus the last `seq` it knows and receives everything newer. Conflicts are solved
  with *last write wins* on `updatedAt`; deletions are tombstones so they reach every phone.
- **No public exposure.** The server only listens on the Tailscale interface (firewall rule), so the phones reach it
  by a stable name even if the home IP changes, and nothing is open to the internet.
- **Pairing by QR.** The server generates a one-time invitation QR (7-day validity); scanning it gives the phone its
  own token. It can also be read from a gallery image when there is no second screen.
- **AI keys stay where they belong.** With the home server, keys stay on the PC: phones only send the photo, and the
  server tries Gemini first (free quota) and falls back to Claude with its own daily budget. Without it, your own key
  stays encrypted on the phone (Android Keystore) and is never synced or backed up.
- **Structured output.** Both models answer with a fixed JSON schema (Gemini `responseSchema`, Claude
  `json_schema`), converted from a single JSON Schema definition.

More detail in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and the requirements in
[docs/REQUIREMENTS.md](docs/REQUIREMENTS.md).

## Tech stack

- **Android:** Kotlin 2.4, Jetpack Compose (Material 3), Room + KSP, WorkManager, ML Kit (document scanner, code
  scanner, barcode scanning, text recognition), coroutines/Flow. AGP 9.5, compileSdk 37, minSdk 26.
- **Server:** Python 3.12, FastAPI + Uvicorn, SQLite (WAL), Pillow, `qrcode`, Google Gemini REST API, Anthropic SDK.
- **Infrastructure:** Tailscale (WireGuard mesh, MagicDNS), Windows scheduled task, firewall restricted to the
  Tailscale interface, daily SQLite backups.

## Project structure

```
app/src/main/java/es/listacompra/
├── datos/          Room entities (with sync fields) and DAO
├── logica/         Pure Kotlin: text normalisation, expressions, quantities, receipt aliases,
│                   receipt ↔ list matching, offline receipt parser, statistics
├── red/            HTTP client for the home server and the sync worker
├── Casa.kt         ViewModel with every user action
├── Camara.kt       Document scanner, ML Kit OCR, QR reading
└── Pantalla*.kt    Compose screens (home, list, shopping mode, review, data, settings)
app/src/test/       Unit tests of the logic layer
servidor/
├── almacen.py      SQLite store: records, sync (LWW), devices and one-time invitations
├── lectura.py      Photo reading with Gemini → Claude, JSON schemas, spend cap
├── servidor.py     FastAPI app, QR pairing, daily backups
├── pruebas/        pytest suite
└── desplegar.ps1   Installs/updates the server on the home PC
docs/               User manual (ES), requirements, architecture, initial design (ES)
```

## Build and run

**Android app**

```bash
./gradlew testDebugUnitTest assembleRelease
```

The release APK is signed with a private key kept outside the repository (`keystore/`, ignored by git) so that new
versions install on top of the old ones without losing data.

**Server**

```bash
cd servidor
python -m venv .venv && .venv/Scripts/pip install -r requisitos.txt
.venv/Scripts/python -m pytest -q pruebas          # tests
.venv/Scripts/python servidor.py                   # serves on :8742
.venv/Scripts/python servidor.py --invitar "Phone of X"   # one-time pairing QR
```

See [servidor/README.md](servidor/README.md) for configuration (AI keys, data folder, Telegram delivery of the QR).

## Testing

- **App:** unit tests for the pure logic (expressions, handwritten quantities, receipt aliases per chain, matching
  receipt lines with list items, the offline receipt parser and the statistics).
- **Server:** pytest suite for pairing (one-time and expiring invitations), authorisation, two-phone sync with
  last-write-wins and tombstones, AI fallback (Gemini → Claude), schema conversion for Gemini, spend cap and backups.
- **Real AI check:** a generated supermarket receipt is read correctly by both providers (weights, 2nd-unit
  discount, totals that add up) in ~3 s with Gemini.

## Roadmap

- [x] Phase 1 — list from photo, shopping mode, receipt from photo, product history, totals, family sync.
- [x] 0.2 — home screen with options, bottom navigation, «Empezar a comprar», pairing from a gallery QR.
- [ ] Phase 2 — weekly charts, price-rise alerts, cheapest shop per product at a glance.
- [ ] Phase 3 — aisle order learned per shop, suggestions («you usually buy eggs every 10 days»), weekly budget,
      digital receipts from e-mail, barcode lookup with Open Food Facts.

## License and credits

- Code under the [MIT License](LICENSE) © 2026 David Romero.
- App icon: shopping-cart glyph from [Material Icons](https://fonts.google.com/icons) by Google
  ([Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)), adapted.
- Libraries are used under their own licenses (AndroidX, ML Kit, FastAPI, Pillow, `qrcode`, Anthropic SDK…).

## Trademarks

Supermarket chain names that appear in the app (e.g. as one-tap suggestions or to recognise the chain on a receipt)
are used only descriptively and belong to their respective owners. Kotlin, Jetpack Compose, Python, FastAPI,
Tailscale, Gemini and Claude are trademarks of their respective owners. This project is personal and is not
affiliated with, sponsored or endorsed by any of them.

## Author

**David Romero** — [github.com/dromero001](https://github.com/dromero001)

Built with the help of Claude (Anthropic) as a pair programmer.
