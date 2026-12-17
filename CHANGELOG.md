# Changelog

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
