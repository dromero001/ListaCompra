# ListaCompra — Architecture

## 1. Overview

```mermaid
flowchart TB
    subgraph Phones["Family phones"]
        A1["Phone A<br/>Compose + Room"]
        A2["Phone B<br/>Compose + Room"]
    end
    subgraph Tailnet["Tailscale tailnet (WireGuard, MagicDNS)"]
        S["Home PC<br/>FastAPI :8742<br/>SQLite"]
    end
    A1 <-->|"/api/sync"| S
    A2 <-->|"/api/sync"| S
    A1 -->|"/api/leer-lista<br/>/api/leer-ticket"| S
    S -->|"1st"| G["Gemini API"]
    S -->|"fallback"| C["Claude API"]
    S -.->|"pairing QR"| T["Telegram"]
```

Two deployable parts:

- **Android app** (`app/`): the whole product lives here; it works alone and offline.
- **Home server** (`servidor/`): shared storage for the family, sync hub and holder of the family's AI keys.

## 2. Android app

### Layers

| Layer | Package / file | Responsibility |
|---|---|---|
| UI | `Pantalla*.kt`, `MainActivity.kt` | Compose screens; a tiny back-stack (`Navegacion`) with bottom-bar tabs rooted at Home. |
| State & actions | `Casa.kt` (AndroidViewModel) | Exposes Room flows as `StateFlow`s; every user action (add, tick, edit, read photo, save receipt, pair…). |
| Domain logic | `logica/` | Pure Kotlin, unit-tested: `normalizar`/`clave` (accents, simple plurals), `separarCantidad`, `proponer` (expressions → product), `aliasPara`, `emparejarConLista`, `leerTicketEnElMovil`, `resumir` (statistics). |
| Persistence | `datos/` | Room entities and a single DAO (`Almacen`); `Compra` projection joining receipt lines with receipt date and shop. |
| Network | `red/Servidor.kt`, `red/Sincronizador.kt` | HTTP client (HttpURLConnection, multipart), settings, sync algorithm, `TrabajoSync` WorkManager worker. |
| Device features | `Camara.kt` | ML Kit document scanner (multi-page, stitched), on-device text recognition, QR from camera or gallery. |

### Data model

```mermaid
erDiagram
    LISTA ||--o{ ARTICULO : contains
    PRODUCTO ||--o{ ARTICULO : "generic product"
    PRODUCTO ||--o{ EXPRESION : "means"
    TIENDA ||--o{ TICKET : "issued"
    TICKET ||--o{ LINEA : has
    PRODUCTO ||--o{ LINEA : "classified as"
    ARTICULO |o--o{ LINEA : "covered by"
    PRODUCTO ||--o{ ALIAS : "learned as"

    LISTA { string id string nombre long creada bool cerrada }
    ARTICULO { string id string texto string detalle double cantidad string unidad double cogido bool comprado string tiendaId }
    PRODUCTO { string id string nombre string preferido }
    EXPRESION { string id string texto string detalle }
    TIENDA { string id string nombre string cadena }
    TICKET { string id string fecha string hora double total string leidoCon string foto }
    LINEA { string id string texto string concreto double cantidad string unidad double precioUnitario double importe double descuento }
    ALIAS { string id string cadena string texto string concreto }
```

Every entity also carries `actualizado` (ms), `borrado` and `pendiente`. Ids are UUIDs generated on the device.
`Ticket.foto` is local to the phone that took it and is not synced.

### Key flows

**List from a photo**

```mermaid
sequenceDiagram
    actor U as User
    participant App
    participant Srv as Home server
    participant AI as Gemini / Claude
    U->>App: Photo of the list (scanner, ≤4 pages)
    App->>App: stitch + resize ≤2000 px
    App->>Srv: POST /api/leer-lista (photo)
    Srv->>AI: image + prompt + known product names + JSON schema
    AI-->>Srv: [{texto, nombre, cantidad, unidad, nota}]
    Srv-->>App: items
    App->>App: apply family expressions and known products (proponer)
    U->>App: review, edit, «Add»
```

**Receipt**

1. Scanner photo → stitched and resized → on-device OCR text (always computed).
2. `POST /api/leer-ticket` with the photo and the OCR text as a hint. If the phone is not paired or the server fails,
   and the user has stored an AI key, the phone sends the same prompt and schema directly to Gemini (then Claude)
   (`LectorIA`, chosen by `leerConRespaldo`). If that is not available either, the OCR text goes through the heuristic
   parser instead (`leerTicketEnElMovil`) and the draft is flagged.
3. Learned aliases for that chain fill each line's generic product; the review screen shows the sum check.
4. On save: shop resolved or created, ticket + lines stored, aliases created/updated, list items matched and ticked.

### Sync algorithm (client side)

1. Collect every entity with `pendiente = true` → `cambios[]` (type, id, data, updatedAt, deleted).
2. `POST /api/sync {desde: lastSeq, cambios}`.
3. For each incoming record: apply it unless the local copy is newer (`local.updatedAt > incoming`) or identical and
   already synced.
4. Mark as synced only the records whose `updatedAt` did not change meanwhile (an edit made during the request stays
   pending).
5. Store the returned `seq`. A `Mutex` prevents overlapping syncs; WorkManager runs it after each change (unique
   work, network required) and every 15 minutes.

## 3. Home server

| File | Responsibility |
|---|---|
| `almacen.py` | SQLite (WAL). Table `registros(tipo, id, datos JSON, actualizado, borrado, seq, autor)`; `dispositivos(token, nombre…)`; `invitaciones(codigo, creado, usado)`. Sync applies a change only if it is not older than the stored one, assigns increasing `seq`, and returns everything after `desde`. Online backup via `sqlite3.backup`. |
| `lectura.py` | One JSON Schema per document type, converted to Gemini's OpenAPI dialect (`esquema_gemini`). `LectorGemini` iterates models and rests the ones returning 429; `Lector` (Claude) has a daily spend cap; `Lectores` returns the first that answers and records `leido_con`. `comprobar_ticket` adds `suma_lineas` and `cuadra`. |
| `servidor.py` | FastAPI app and bearer-token dependency; endpoints `/api/salud`, `/api/emparejar`, `/api/sync`, `/api/leer-lista`, `/api/leer-ticket`; received photos archived by date; daily backup thread; `--invitar` CLI builds the QR from the machine's Tailscale DNS name. |
| `desplegar.ps1` | Copies the code, creates the venv, registers the logon task and the firewall rule (TCP 8742 on the Tailscale interface only). |

### Security model

- Network: only reachable inside the tailnet (WireGuard). HTTP inside the tunnel; the Android network security config
  allows cleartext only for `*.ts.net`.
- Devices: each phone holds a random 32-byte token obtained with a one-time, expiring invitation code.
- Secrets: the server's AI keys and Telegram settings live in files on the home PC, outside the repository.
- Phone keys (optional, for direct AI): stored encrypted with AES-GCM under an Android Keystore key that cannot be
  exported (`Cofre`); never synced and excluded from cloud backup and device transfer (`res/xml/copias*.xml`). A key
  that can no longer be decrypted is dropped and the user is asked to paste it again.

## 4. Testing

| Suite | What it covers |
|---|---|
| `app/src/test/.../LogicaTest.kt` | Normalisation and plurals, handwritten quantities, expressions vs. known products vs. AI names, aliases per chain, receipt ↔ list matching, offline receipt parser (weights, discounts, totals, dates), statistics per period. |
| `app/src/test/.../RespaldoTest.kt`, `ia/`, `red/` | Reading fallback (server → own key → reasons), cancellation; key vault (undecryptable keys dropped); API error messages and model retry; Gemini schema conversion; parsing of the reading JSON; demo data consistency. |
| `servidor/pruebas/test_servidor.py` | Health without token, one-time and expiring invitations, 401 without/with a bad token, two-phone sync with last-write-wins and tombstones, unknown types ignored, known products passed to the reader, sum check, spend cap, Gemini schema conversion, Gemini → Claude fallback, overall reading deadline, backups. |

## 5. Decisions and trade-offs

| Decision | Why | Trade-off |
|---|---|---|
| Own home server instead of Firebase | Family data stays at home; no vendor lock-in. | The server must be on to sync (phones still work offline). |
| Tailscale instead of opening a port | Home connection may be behind CGNAT and changes IP; no exposure to the internet. | Each phone needs the Tailscale app. |
| Generic record store on the server | Adding a field or entity on the app needs no server migration. | Queries and statistics are done on the phones. |
| Last-write-wins | Simple and predictable for a few family members. | Concurrent edits of the same item keep only the newest. |
| AI on the server for paired phones | The family's keys stay on the PC; models can be swapped without a new APK. | Reading needs the connection; mitigated by the user's own key on the phone (optional) and the on-device OCR fallback. |
| Optional direct AI from the phone (0.3) | Single users without a home server can read photos with their own key. | Prompts and schemas duplicated in `LectorIA.kt`; model changes need a new APK. |
| Gemini first, Claude as fallback | Free quota for a few photos a week; quality fallback when the quota is exhausted. | Two prompts/schemas kept in sync (a single JSON Schema solves it). |
