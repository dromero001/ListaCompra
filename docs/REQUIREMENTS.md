# ListaCompra — Requirements

Requirements gathered with the user (a family in Spain doing the weekly shopping in person, in several supermarkets).
Status: ✅ done · 🟡 partial · ⬜ planned.

## 1. Functional requirements

### Shopping list

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-01 | Create the list from a **photo of a handwritten list**. | Each written line becomes a proposed item showing the original text; the user can edit or discard each one before adding. | ✅ |
| RF-02 | Items express **what is needed, not necessarily how much**. Quantity is optional. | «leche» is valid without quantity; «6 leche», «leche x6», «leche (6)», «2 kg naranjas» are parsed into quantity + unit. | ✅ |
| RF-03 | **Family expressions** are editable and remembered. | «leche de la mía» can be saved as *Leche · sin lactosa* and is applied to later lists; the expressions screen lists, edits and deletes them. | ✅ |
| RF-04 | Add, edit and remove items by hand. | Typing in the list adds an item; long-press opens the editor. | ✅ |
| RF-05 | Start a new list keeping the history. | The previous list is closed, not deleted; tickets and prices remain. | ✅ |

### In the shop

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-06 | Explicit **«Start shopping»** mode with the shop chosen in one tap. | Known shops and the main chains (Eroski, Mercadona, Lidl, BM, Aldi) are offered; any other shop can be typed. | ✅ |
| RF-07 | Tick items as they go into the cart; partial quantities. | Tapping moves an item to «in the cart»; with a written quantity, −/+ counts 2/6, 4/6…; a progress bar shows N of M. | ✅ |
| RF-08 | **One list, several shops.** | Items not found stay pending for another shop; each ticked item records the shop where it was taken. | ✅ |
| RF-09 | Finishing the shopping offers the receipt photo. | «Finish» → «Receipt photo» or «Later». | ✅ |

### Receipts

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-10 | Read a **receipt photo** from any shop. | Shop name and chain, date, time, total and lines (text, quantity, unit/weight, unit price, amount, line discount) are extracted. | ✅ |
| RF-11 | Long receipts in several photos. | Up to 4 pages are stitched vertically into one image. | ✅ |
| RF-12 | Check the reading. | The review screen shows whether the sum of lines matches the total (±0.05 €) and lets the user fix any field, add or delete lines. | ✅ |
| RF-13 | **Learn each chain's abbreviations.** | After confirming that «LCH S/LACT SEMI» is *Leche*, the next receipts of that chain fill it in automatically («✓ learned»). | ✅ |
| RF-14 | Real quantities come from the receipt and **update the list**. | Saving a receipt ticks the matching list items (same product, or same generic name) with that shop. | ✅ |
| RF-15 | Works when the AI is not reachable. | Without the server (not paired, unreachable or failing) the phone reads the photo with the user's own AI key if one is configured; otherwise, or if that fails too, it reads the text with on-device OCR and a heuristic parser, flagged for careful review. | ✅ |
| RF-16 | Import digital receipts from e-mail (Mercadona and others). | — | ⬜ |

### History and statistics

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-17 | Two product levels: **generic** («Leche») and **concrete** («Leche sin lactosa semidesnatada 1 L»). | Lists use generic products; receipt lines keep the concrete description. | ✅ |
| RF-18 | **Product history** with place and price of every purchase. | Date, shop, quantity, unit/kg price and discount per purchase; total spent; cheapest shop seen. | ✅ |
| RF-19 | Totals **per shop, per day, per week and per product**. | Selectable period: this week, last week, this month, all. | ✅ |
| RF-20 | Weekly charts and price-rise alerts. | — | ⬜ |
| RF-21 | Aisle order learned per shop; purchase-frequency suggestions; weekly budget. | — | ⬜ |

### Family and devices

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-22 | **Shared by the family** in near real time. | Changes are uploaded right after being made and every 15 min; other phones receive them on their next sync. | ✅ |
| RF-23 | Pair a phone securely and easily. | One-time QR (7-day validity) from the server; can be scanned with the camera or read from a gallery image. | ✅ |
| RF-24 | The server can move to another computer or IP. | Phones address it by a stable Tailscale name; the server URL is stored in the app and replaced by scanning a new QR. | ✅ |

### Help

| ID | Requirement | Acceptance criteria | Status |
|---|---|---|---|
| RF-25 | **In-app help** screen. | «Ayuda», reachable from Home and Settings, explains getting started and each feature in one section each. | ✅ |
| RF-26 | **Welcome guide** on first launch. | Five steps (list photo, shopping mode, receipt photo, spending, AI key or server); can be skipped and replayed from «Ayuda». | ✅ |

## 2. Non-functional requirements

| ID | Requirement | How it is met |
|---|---|---|
| RNF-01 | **Offline-first**: usable in a shop without signal. | Full local copy in Room; changes flagged as pending and synced by WorkManager when the network is back. |
| RNF-02 | **Privacy**: no family data on third-party clouds except the photo sent to read it. | Data lives on the phones and a home PC; the server is reachable only through Tailscale (WireGuard); firewall rule limited to the Tailscale interface. |
| RNF-03 | **Secrets are protected.** | AI keys for the server path and Telegram settings are on the home PC, outside the repository. Optionally (owner decision, 2026-12-19) each phone holds the user's own AI keys, encrypted with an Android Keystore AES-GCM key, never synced and excluded from Android backups and device transfer. Phones also hold their own device token. |
| RNF-04 | **Low cost.** | Gemini free tier first; Claude only as fallback with a daily spend cap (1 USD) on the server, and per phone as well when the phone uses its own key. On Mondays (main shopping day) other processes sharing the key skip the app's main model. |
| RNF-05 | **Reading speed.** | A typical receipt is read in ~3 s with Gemini; images are resized to ≤2000 px before upload. |
| RNF-06 | **Consistency** with several writers. | UUIDs created on the device, last-write-wins on `updatedAt`, tombstones for deletions, server sequence numbers for incremental sync. |
| RNF-07 | **Durability.** | SQLite in WAL mode on the server; daily online backups (30 kept); every phone also holds the whole data set. |
| RNF-08 | **Updates without data loss.** | Release APK always signed with the same private key; Room schema changes require a non-destructive migration. |
| RNF-09 | **Compatibility.** | Android 8.0+ (minSdk 26) with Google Play services; tested on a Galaxy S10+ (Android 12). |
| RNF-10 | **Accessibility in the shop.** | Large touch targets in shopping mode, one-tap ticking, high-contrast progress. |
| RNF-11 | **Maintainability.** | Business logic in pure Kotlin (`logica/`) and covered by unit tests; server covered by pytest. |
| RNF-12 | **Language.** | UI and code in Spanish (users are Spanish speakers). |
