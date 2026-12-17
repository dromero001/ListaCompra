# ListaCompra — home server

Small FastAPI + SQLite service that the family phones reach through **Tailscale**. It stores the shared data, syncs
the phones, pairs new devices with a one-time QR and reads photos (handwritten lists and receipts) with AI.

## Run

```bash
python -m venv .venv
.venv/Scripts/pip install -r requisitos.txt
.venv/Scripts/python -m pytest -q pruebas
.venv/Scripts/python servidor.py              # http://0.0.0.0:8742
```

On the home PC, `desplegar.ps1` (as administrator) installs it as a logon task, creates the venv and opens TCP 8742
**only on the Tailscale interface**.

## Configuration

| Setting | Where | Default |
|---|---|---|
| Data folder (SQLite, photos, backups, logs, `config.json`) | env `LISTACOMPRA_DATOS` | `datos` next to the code folder |
| Port | env `LISTACOMPRA_PUERTO` | `8742` |
| Install folder (`desplegar.ps1`) | `-Destino` or env `LISTACOMPRA_DESTINO` | `C:\ListaCompra` |
| Gemini key | `config.json` → `"ia": {"gemini_clave": "<file with {\"clave\": ...}>"}` or `"gemini_config_compartida"` (another program's config with `ia.proveedores`) | — |
| Claude key (fallback) | `config.json` → `"ia": {"claude_claves": "<file with {\"api_key\", \"workspace_id\"}>"}` | disabled if missing |
| Claude daily spend cap | `lectura.TOPE_DIARIO_USD` | 1 USD |
| Telegram delivery of the pairing QR (optional) | `config.json` → `"telegram": {"chat_id": "...", "token": "..."}` (or `"token_fichero"`) | QR saved as PNG only |

None of these files are in the repository.

## Pair a phone

```bash
.venv/Scripts/python servidor.py --invitar "Phone of X"
```

Creates a one-time invitation (valid 7 days) and a QR with `{"app": "ListaCompra", "servidor": "http://<machine>.<tailnet>.ts.net:8742", "codigo": "..."}`.
The phone scans it (Settings → Scan server QR) and receives its own token.

## API

All endpoints except `/api/salud` and `/api/emparejar` need `Authorization: Bearer <device token>`.

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/salud` | — | `{"ok": true}` |
| POST | `/api/emparejar` | `{"codigo", "nombre"}` | `{"token"}` · 403 if the code is invalid, used or expired |
| POST | `/api/sync` | `{"desde": seq, "cambios": [{"tipo","id","datos","actualizado","borrado"}]}` | `{"seq", "cambios": [...]}` |
| POST | `/api/leer-lista` | multipart `foto` | `{"articulos": [{"texto","nombre","cantidad","unidad","nota"}], "leido_con"}` |
| POST | `/api/leer-ticket` | multipart `foto`, optional `texto_ocr` | `{"tienda", "fecha", "hora", "total", "lineas": [...], "suma_lineas", "cuadra", "leido_con"}` · 503 if no AI could read it |

Valid record types: `tienda`, `producto`, `expresion`, `lista`, `articulo`, `ticket`, `linea`, `alias`.
