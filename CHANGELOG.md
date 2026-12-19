# Changelog

## 0.3.1 — 2026-12-19

- **AI keys and Android backups:** the encrypted keys (`cofre.xml`) are excluded from cloud backup, device transfer
  and legacy full backup, because the Keystore key that decrypts them never leaves the phone. A stored key that can
  no longer be decrypted is dropped (Settings no longer shows it as saved) and the app asks to paste it again.
- The key fields use a password keyboard without autocorrect or suggestions.
- Direct AI errors now show the API's own message (e.g. «HTTP 400: API key not valid») instead of just the code,
  and other Gemini models are no longer tried after 400/401/403.
- Cancelling a photo reading no longer falls through to the next reader.
- **Claude spending cap per phone:** when the phone reads with the user's own Claude key, it stops at 1 USD per day
  (same per-token prices as the server's cap).
- The receipt's chain is normalised to a known one («EROSKI CITY» → «Eroski»), so learned abbreviations keep
  matching with the brand-neutral receipt prompt; unknown chains are kept as the AI gives them.
- Docs: AI keys may also live on each phone, encrypted and never synced or backed up (owner decision,
  2026-12-19; RNF-03, RF-15, architecture, README/LEEME); requirements for the help screen (RF-25) and the welcome
  guide (RF-26).
- Server: a 100 s overall deadline per reading (the phone waits 120 s), so it stops trying more models or Claude
  once the phone has given up.
- Demo data: «2 kg manzanas» with its quantity and unit (was «2 kg naranjas» → Manzana); the public screenshot
  `docs/capturas/lista.png` still shows the old text until it is retaken.
- More unit tests: key vault, reading fallback, error messages, spend cap, chain normalisation, Gemini schema
  conversion, response parsing, demo data, server deadline.

## 0.3 — 2026-12-17

- **Bring your own AI key:** Settings → «Inteligencia artificial» stores a Gemini key (free) and optionally a Claude
  key, encrypted with the Android Keystore (AES-GCM). Photos are read by the home server when the phone is paired;
  otherwise, or if the server fails, directly from the phone with the user's key (same prompts and JSON schemas as
  the server); without any, receipts fall back to on-device OCR.
- **In-app help:** «Ayuda» screen (from Home and Settings) with getting started and one section per feature, and a
  5-step welcome guide on first launch (can be skipped and replayed).
- The server is now optional for single users; brand-neutral receipt prompt.
- `demo` build type with invented data, installed side by side, for screenshots.

## 0.2 — 2026-12-16

- Home screen with the available options as cards and a weekly summary (pending items, spend this week).
- Bottom navigation bar: Home · List · Tickets · Products · Spending.
- **«Empezar a comprar»**: choose the shop in one tap and enter the shopping mode (large items, progress bar,
  −/+ for quantities, «Finish shopping» offers the receipt photo).
- The list no longer asks for the shop while preparing it at home.
- Pair a phone from a **QR saved in the gallery** (no second screen needed).

## 0.1 — 2026-12-16

- List from a photo of a handwritten list, with optional quantities and family expressions.
- Ticking items in the shop, one list for several shops.
- Receipt from a photo (multi-page), sum check, per-chain learning of abbreviations, list items ticked on save.
- On-device OCR fallback when the server is unreachable.
- Product history, cheapest shop seen, preferred variant; statistics per shop, day, week and product.
- Family sync through the home server (Tailscale), one-time QR pairing.

### Server

- FastAPI + SQLite record store with incremental sync (last-write-wins, tombstones), devices and one-time
  invitations, daily backups.
- Photo reading with Gemini first and Claude as fallback (daily spend cap), shared JSON Schema for both.
- Monday quota reservation: the other processes sharing the Gemini key skip the app's main model on Mondays.
