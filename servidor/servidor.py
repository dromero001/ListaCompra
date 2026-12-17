# -*- coding: utf-8 -*-
"""Servidor de ListaCompra para la familia (corre en el PC de casa; los móviles llegan por Tailscale).

    pythonw servidor.py                      # arranca el servidor (puerto 8742)
    python servidor.py --invitar "Móvil de X"  # QR para emparejar un móvil (se manda por Telegram y se guarda en PNG)

API (todo con «Authorization: Bearer <token>» salvo /api/salud y /api/emparejar):
    GET  /api/salud                → {"ok": true}
    POST /api/emparejar            {"codigo", "nombre"} → {"token"}
    POST /api/sync                 {"desde", "cambios": [...]} → {"seq", "cambios": [...]}
    POST /api/leer-lista           foto (multipart) → {"articulos": [...]}
    POST /api/leer-ticket          foto (+ texto_ocr) → {"tienda", "fecha", "hora", "total", "lineas", "cuadra"}
"""
import argparse
import datetime
import json
import logging
import logging.handlers
import os
import subprocess
import sys
import threading
import time
import uuid

AQUI = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, AQUI)
import almacen as mod_almacen  # noqa: E402
import lectura  # noqa: E402

# Por defecto, la carpeta «datos» junto a la del código (instalado: <destino>\servidor y <destino>\datos)
DATOS = os.environ.get("LISTACOMPRA_DATOS", os.path.join(os.path.dirname(AQUI), "datos"))
PUERTO = int(os.environ.get("LISTACOMPRA_PUERTO", "8742"))
COPIAS_A_GUARDAR = 30
# Envío del QR por Telegram (opcional): en DATOS\config.json, que no está en el repositorio:
#   {"telegram": {"chat_id": "...", "token_fichero": "ruta a un .py con TOKEN = '...'"}}  (o "token" directamente)


def config_local():
    try:
        with open(os.path.join(DATOS, "config.json"), encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return {}
logger = logging.getLogger("listacompra")


def configurar_log():
    os.makedirs(DATOS, exist_ok=True)
    manejador = logging.handlers.RotatingFileHandler(os.path.join(DATOS, "servidor.log"), maxBytes=2_000_000,
                                                     backupCount=3, encoding="utf-8")
    manejador.setFormatter(logging.Formatter("%(asctime)s %(levelname)s %(message)s"))
    logger.addHandler(manejador)
    logger.setLevel(logging.INFO)


def crear_app(almacen, lector):
    from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, UploadFile

    app = FastAPI(title="ListaCompra")

    def autorizado(authorization: str = Header(default="")):
        nombre = almacen.dispositivo(authorization.removeprefix("Bearer ").strip())
        if nombre is None:
            raise HTTPException(status_code=401, detail="móvil no emparejado")
        return nombre

    def conocidos():
        return [str(d.get("nombre") or "") for d in almacen.registros("producto").values()]

    @app.get("/api/salud")
    def salud():
        return {"ok": True, "servidor": "ListaCompra", "hora": int(time.time() * 1000)}

    @app.post("/api/emparejar")
    def emparejar(datos: dict):
        token = almacen.emparejar(str(datos.get("codigo") or ""), str(datos.get("nombre") or "móvil"))
        if token is None:
            raise HTTPException(status_code=403, detail="código no válido o ya usado")
        logger.info("emparejado «%s»", datos.get("nombre"))
        return {"token": token}

    @app.post("/api/sync")
    def sync(datos: dict, quien: str = Depends(autorizado)):
        seq, cambios, aplicados = almacen.sincronizar(int(datos.get("desde") or 0), datos.get("cambios") or [], quien)
        if aplicados:
            logger.info("sync de «%s»: %d cambios aplicados; %d para devolver", quien, aplicados, len(cambios))
        return {"seq": seq, "cambios": cambios}

    def _guardar_foto(foto, carpeta):
        destino = os.path.join(DATOS, "fotos", carpeta, datetime.date.today().isoformat())
        os.makedirs(destino, exist_ok=True)
        with open(os.path.join(destino, "%s.jpg" % uuid.uuid4().hex[:12]), "wb") as f:
            f.write(foto)

    @app.post("/api/leer-lista")
    async def leer_lista(foto: UploadFile = File(...), quien: str = Depends(autorizado)):
        contenido = await foto.read()
        _guardar_foto(contenido, "listas")
        try:
            resultado = lector.leer_lista(contenido, conocidos())
        except lectura.SinIA as error:
            logger.warning("lista de «%s»: %s", quien, error)
            raise HTTPException(status_code=503, detail=str(error))
        logger.info("lista de «%s»: %d artículos (%s)", quien, len(resultado["articulos"]), resultado.get("leido_con"))
        return resultado

    @app.post("/api/leer-ticket")
    async def leer_ticket(foto: UploadFile = File(...), texto_ocr: str = Form(default=""),
                          quien: str = Depends(autorizado)):
        contenido = await foto.read()
        _guardar_foto(contenido, "tickets")
        try:
            resultado = lector.leer_ticket(contenido, conocidos(), texto_ocr or None)
        except lectura.SinIA as error:
            logger.warning("ticket de «%s»: %s", quien, error)
            raise HTTPException(status_code=503, detail=str(error))
        logger.info("ticket de «%s»: %s, %d líneas, total %s (%s; %s)", quien, resultado["tienda"].get("nombre"),
                    len(resultado["lineas"]), resultado.get("total"), "cuadra" if resultado["cuadra"] else "NO cuadra",
                    resultado.get("leido_con"))
        return resultado

    return app


def copias_diarias(almacen):
    """Una copia de la base al arrancar y cada 24 h; se guardan las últimas COPIAS_A_GUARDAR."""
    carpeta = os.path.join(DATOS, "copias")
    while True:
        try:
            almacen.copia(os.path.join(carpeta, "listacompra_%s.db" % time.strftime("%Y%m%d")))
            copias = sorted(f for f in os.listdir(carpeta) if f.endswith(".db"))
            for vieja in copias[:-COPIAS_A_GUARDAR]:
                os.remove(os.path.join(carpeta, vieja))
        except Exception:  # noqa: B902
            logger.exception("copia de seguridad")
        time.sleep(24 * 3600)


def direccion_tailscale():
    """http://<nombre>.<red>.ts.net:PUERTO (el nombre de este PC en Tailscale, que no cambia con la IP)."""
    for exe in ("tailscale", r"C:\Program Files\Tailscale\tailscale.exe"):
        try:
            salida = subprocess.run([exe, "status", "--json"], capture_output=True, text=True, timeout=20).stdout
            nombre = json.loads(salida)["Self"]["DNSName"].rstrip(".")
            return "http://%s:%d" % (nombre, PUERTO)
        except Exception:  # noqa: B902
            continue
    raise RuntimeError("no encuentro Tailscale en este PC")


def invitar(almacen, nombre):
    import qrcode
    import requests
    codigo = almacen.nueva_invitacion()
    contenido = json.dumps({"app": "ListaCompra", "servidor": direccion_tailscale(), "codigo": codigo,
                            "nombre": nombre}, ensure_ascii=False)
    ruta = os.path.join(DATOS, "invitacion_%s.png" % time.strftime("%Y%m%d_%H%M%S"))
    qrcode.make(contenido).save(ruta)
    print("QR guardado en", ruta)
    telegram = config_local().get("telegram") or {}
    if not telegram.get("chat_id"):
        print("sin Telegram configurado (DATOS\\config.json): enseña el PNG en otra pantalla")
        return
    try:
        token = telegram.get("token")
        if not token and telegram.get("token_fichero"):
            # leído del fichero sin importarlo (puede ser el de otro programa con sus propias librerías)
            import re
            with open(telegram["token_fichero"], encoding="utf-8") as f:
                token = re.search(r"^TOKEN\s*=\s*['\"]([^'\"]+)['\"]", f.read(), re.M).group(1)
        with open(ruta, "rb") as f:
            r = requests.post("https://api.telegram.org/bot%s/sendPhoto" % token, timeout=60,
                              data={"chat_id": telegram["chat_id"],
                                    "caption": "🛒 ListaCompra: QR para emparejar «%s» (un solo uso, 7 días). "
                                               "En la app: Ajustes → Escanear QR del servidor. Antes, Tailscale "
                                               "instalado y conectado en ese móvil." % nombre},
                              files={"photo": ("qr.png", f.read())})
        print("mandado por Telegram:", r.status_code)
    except Exception as error:  # noqa: B902
        print("no pude mandarlo por Telegram:", error)


def main():
    argumentos = argparse.ArgumentParser()
    argumentos.add_argument("--invitar", metavar="NOMBRE")
    args = argumentos.parse_args()
    configurar_log()
    almacen = mod_almacen.Almacen(os.path.join(DATOS, "listacompra.db"))
    if args.invitar:
        invitar(almacen, args.invitar)
        return
    lectura.configurar(config_local().get("ia"))
    lector = lectura.lectores_de_este_pc(lectura.Gasto(os.path.join(DATOS, "gasto_ia.json")), logger)
    logger.info("lectura: Gemini (%s)%s", lectura.clave_gemini()[1],
                " y Claude de respaldo" if len(lector.lectores) > 1 else "")
    threading.Thread(target=copias_diarias, args=(almacen,), daemon=True, name="copias").start()
    import uvicorn
    logger.info("arranco en el puerto %d", PUERTO)
    uvicorn.run(crear_app(almacen, lector), host="0.0.0.0", port=PUERTO, log_level="warning",
                log_config=None)


if __name__ == "__main__":
    main()
