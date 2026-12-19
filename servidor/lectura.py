# -*- coding: utf-8 -*-
"""Lectura de fotos con IA: la lista de la compra escrita a mano y los tickets de supermercado.

16/12/2026, David: «vamos a empezar por usar Gemini, su cuota gratuita, por si en un futuro retiro mi suscripción a
Claude». Primero GEMINI (gratis; varios modelos por si uno se queda sin cuota) y, si falla y hay clave de Claude, CLAUDE
(con tope de gasto diario propio, TOPE_DIARIO_USD).

Claves del servidor (los móviles emparejados no las necesitan; quien no tenga servidor puede poner la suya, cifrada, en
el móvil), con las rutas en el config.json local de los datos, sección
"ia" (ver servidor/README.md):
  - "gemini_clave": fichero {"clave": "..."}; o "gemini_config_compartida": el config.json de otro programa con
    ia.proveedores[{"tipo": "gemini", "clave": ...}] (entonces comparte su cuota gratuita).
  - "claude_claves": fichero {"api_key": "...", "workspace_id": "..."} (sin él, solo Gemini).
Devuelve JSON con un esquema fijo (salida estructurada).
"""
import base64
import io
import json
import os
import threading
import time

import requests

RUTA_CLAVE_GEMINI = None
RUTA_CONFIG_COMPARTIDA = None
URL_GEMINI = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent"
MODELOS_GEMINI = ["gemini-2.5-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-flash-lite-latest"]
RUTA_CLAVES = None


def configurar(ia):
    """Rutas de las claves desde el config.json local del servidor (sección "ia")."""
    global RUTA_CLAVE_GEMINI, RUTA_CONFIG_COMPARTIDA, RUTA_CLAVES
    RUTA_CLAVE_GEMINI = (ia or {}).get("gemini_clave")
    RUTA_CONFIG_COMPARTIDA = (ia or {}).get("gemini_config_compartida")
    RUTA_CLAVES = (ia or {}).get("claude_claves")


MODELO = "claude-sonnet-5-5"
PRECIO_POR_MILLON = (2.00, 10.00)  # entrada, salida (USD)
TOPE_DIARIO_USD = 1.0
PLAZO_SEG = 90
# Plazo para toda una lectura (todos los modelos de Gemini y Claude): el móvil espera 120 s y, si no llega respuesta,
# lee la misma foto con la clave del usuario; seguir probando modelos después solo gastaría cuota para nada.
PLAZO_TOTAL_SEG = 100
LADO_MAXIMO = 2000  # px: los tickets son largos; más no mejora la lectura

UNIDADES = ["ud", "kg", "g", "l", "ml", "paquete", "docena", "brick", "bote", "lata", "botella", "bolsa", "caja"]

ESQUEMA_LISTA = {
    "type": "object",
    "properties": {"articulos": {"type": "array", "items": {
        "type": "object",
        "properties": {
            "texto": {"type": "string"},
            "nombre": {"type": "string"},
            "cantidad": {"type": ["number", "null"]},
            "unidad": {"type": ["string", "null"], "enum": UNIDADES + [None]},
            "nota": {"type": ["string", "null"]}},
        "required": ["texto", "nombre", "cantidad", "unidad", "nota"], "additionalProperties": False}}},
    "required": ["articulos"], "additionalProperties": False}

PREGUNTA_LISTA = """Es la foto de una lista de la compra escrita a mano, en español, de una familia de España.
Devuelve un artículo por cada línea o cosa apuntada, en el mismo orden:
- texto: lo que pone, tal cual (respeta expresiones como «leche de la mía» o «el pan de siempre»).
- nombre: el producto genérico, corto, en español y en singular con mayúscula inicial («Leche», «Pan», «Plátano», «Papel higiénico»). %s
- cantidad: solo si está apuntada (número; «media docena» = 6 con unidad «ud», «1/2 kg» = 0.5 con «kg»). Si no, null.
- unidad: la de la cantidad si se dice (%s); si no, null.
- nota: marca, tipo o detalle que añada la línea («sin lactosa», «la de los niños»), o null.
No inventes nada que no esté escrito. Ignora lo tachado. Si una palabra no se lee, pon tu mejor lectura en texto."""

ESQUEMA_TICKET = {
    "type": "object",
    "properties": {
        "tienda": {"type": "object", "properties": {
            "nombre": {"type": "string"}, "cadena": {"type": ["string", "null"]},
            "direccion": {"type": ["string", "null"]}, "nif": {"type": ["string", "null"]}},
            "required": ["nombre", "cadena", "direccion", "nif"], "additionalProperties": False},
        "fecha": {"type": ["string", "null"]},
        "hora": {"type": ["string", "null"]},
        "total": {"type": ["number", "null"]},
        "lineas": {"type": "array", "items": {
            "type": "object",
            "properties": {
                "texto": {"type": "string"},
                "cantidad": {"type": "number"},
                "unidad": {"type": "string", "enum": UNIDADES},
                "precio_unitario": {"type": ["number", "null"]},
                "importe": {"type": "number"},
                "descuento": {"type": "number"},
                "generico": {"type": "string"},
                "concreto": {"type": "string"}},
            "required": ["texto", "cantidad", "unidad", "precio_unitario", "importe", "descuento", "generico",
                         "concreto"], "additionalProperties": False}}},
    "required": ["tienda", "fecha", "hora", "total", "lineas"], "additionalProperties": False}

PREGUNTA_TICKET = """Es la foto de un ticket de compra de un supermercado de España.
Devuelve:
- tienda: nombre comercial del establecimiento; cadena (la marca del supermercado); dirección y NIF si salen.
- fecha (AAAA-MM-DD) y hora (HH:MM) de la compra; total pagado.
- lineas: una por producto comprado, en el orden del ticket:
  - texto: la descripción tal cual sale en el ticket (con sus abreviaturas).
  - cantidad y unidad: unidades («ud») o peso («kg») si es a granel («0,734 kg x 2,49 €/kg» → 0.734 «kg»).
  - precio_unitario: precio por unidad o por kg si sale; si no, null.
  - importe: lo que suma esa línea en el ticket, antes de descuentos.
  - descuento: lo que se descuenta a ESA línea (promociones, 2.ª unidad, cupones que salen debajo), en positivo; 0 si nada.
  - generico: producto genérico corto en español y singular («Leche», «Plátano», «Pan de molde»). %s
  - concreto: el producto completo y legible, con tipo, marca y formato si se deducen
    («Leche sin lactosa semidesnatada 1 L», con la marca si sale). No inventes la marca si no se deduce.
No incluyas como líneas el total, el IVA, la forma de pago, las bolsas de cambio ni los descuentos ya repartidos
(las bolsas que se cobran sí son una línea). Si una línea no se lee bien, pon tu mejor lectura."""


class SinIA(Exception):
    """No se pudo leer con la IA (tope del día, error, rechazo o respuesta rara)."""


class Plazo:
    """Hasta cuándo se puede seguir intentando una lectura (reloj monótono, inyectable en las pruebas)."""

    def __init__(self, segundos, reloj=time.monotonic):
        self.reloj = reloj
        self.fin = reloj() + segundos

    def queda(self):
        return self.fin - self.reloj()

    def espera(self, maximo=PLAZO_SEG):
        """Lo que puede esperar una petición: su máximo, sin pasarse del plazo (al menos 1 s)."""
        return max(1, min(maximo, self.queda()))


class Gasto:
    def __init__(self, ruta, tope=TOPE_DIARIO_USD):
        self.ruta, self.tope = ruta, tope
        self._cerrojo = threading.Lock()

    def _leer(self):
        try:
            with open(self.ruta, encoding="utf-8") as f:
                return json.load(f)
        except (OSError, ValueError):
            return {}

    def de_hoy(self):
        return float(self._leer().get(time.strftime("%Y-%m-%d"), 0))

    def queda(self):
        return self.de_hoy() < self.tope

    def sumar(self, usd):
        with self._cerrojo:
            datos = self._leer()
            hoy = time.strftime("%Y-%m-%d")
            datos[hoy] = round(float(datos.get(hoy, 0)) + usd, 6)
            os.makedirs(os.path.dirname(os.path.abspath(self.ruta)), exist_ok=True)
            with open(self.ruta, "w", encoding="utf-8") as f:
                json.dump(datos, f)


def reducir(foto, lado=LADO_MAXIMO):
    """(media_type, bytes) en JPEG con el lado mayor ≤ lado."""
    from PIL import Image, ImageOps
    imagen = ImageOps.exif_transpose(Image.open(io.BytesIO(foto))).convert("RGB")
    imagen.thumbnail((lado, lado))
    salida = io.BytesIO()
    imagen.save(salida, "JPEG", quality=85)
    return "image/jpeg", salida.getvalue()


def esquema_gemini(esquema):
    """JSON Schema → el esquema de Gemini (OpenAPI: tipos en mayúsculas, «nullable», sin additionalProperties)."""
    if not isinstance(esquema, dict):
        return esquema
    salida = {}
    tipo = esquema.get("type")
    if isinstance(tipo, list):
        salida["nullable"] = "null" in tipo
        tipo = next(t for t in tipo if t != "null")
    if tipo:
        salida["type"] = tipo.upper()
    if "enum" in esquema:
        valores = [v for v in esquema["enum"] if v is not None]
        if len(valores) < len(esquema["enum"]):
            salida["nullable"] = True
        salida["enum"] = valores
    if "properties" in esquema:
        salida["properties"] = {k: esquema_gemini(v) for k, v in esquema["properties"].items()}
        salida["propertyOrdering"] = list(esquema["properties"])
    if "required" in esquema:
        salida["required"] = esquema["required"]
    if "items" in esquema:
        salida["items"] = esquema_gemini(esquema["items"])
    return salida


def clave_gemini():
    """(clave, de_donde) o (None, motivo)."""
    try:
        with open(RUTA_CLAVE_GEMINI, encoding="utf-8") as f:
            return json.load(f)["clave"], "propia"
    except (OSError, ValueError, KeyError, TypeError):
        pass
    try:
        with open(RUTA_CONFIG_COMPARTIDA, encoding="utf-8") as f:
            for p in json.load(f)["ia"]["proveedores"]:
                if p.get("tipo") == "gemini" and p.get("clave"):
                    return p["clave"], "compartida"
    except (OSError, ValueError, KeyError, TypeError):
        pass
    return None, "sin clave de Gemini"


class LectorGemini:
    nombre = "Gemini"

    def __init__(self, clave=None, modelos=None, sesion=None, dormir=time.sleep):
        self.clave = clave if clave is not None else clave_gemini()[0]
        self.modelos = modelos or MODELOS_GEMINI
        self.sesion = sesion or requests.Session()
        self.descanso = {}  # modelo → hasta cuándo no se le pregunta (sin cuota)
        self.dormir = dormir

    def _preguntar(self, foto, pregunta, esquema, plazo=None):
        if not self.clave:
            raise SinIA("sin clave de Gemini")
        tipo, datos = reducir(foto)
        cuerpo = {"contents": [{"parts": [{"inlineData": {"mimeType": tipo, "data": base64.b64encode(datos).decode()}},
                                          {"text": pregunta}]}],
                  "generationConfig": {"temperature": 0, "responseMimeType": "application/json",
                                       "responseSchema": esquema_gemini(esquema)}}
        errores = []
        for modelo in self.modelos:
            if self.descanso.get(modelo, 0) > time.time():
                errores.append("%s sin cuota" % modelo)
                continue
            if plazo is not None and plazo.queda() <= 0:
                errores.append("sin tiempo para más modelos")
                break
            try:
                r = self.sesion.post(URL_GEMINI % modelo, json=cuerpo,
                                     timeout=PLAZO_SEG if plazo is None else plazo.espera(),
                                     headers={"x-goog-api-key": self.clave, "Content-Type": "application/json"})
            except requests.RequestException as error:
                errores.append("%s: %s" % (modelo, type(error).__name__))
                continue
            if r.status_code == 429:
                self.descanso[modelo] = time.time() + 600
                errores.append("%s sin cuota (429)" % modelo)
                continue
            if r.status_code != 200:
                errores.append("%s: HTTP %d" % (modelo, r.status_code))
                continue
            try:
                return json.loads(r.json()["candidates"][0]["content"]["parts"][0]["text"])
            except (ValueError, KeyError, IndexError, TypeError):
                errores.append("%s: respuesta rara" % modelo)
        raise SinIA("Gemini: " + "; ".join(errores))


class Lector:
    """Claude (de respaldo)."""
    nombre = "Claude"

    def __init__(self, gasto, cliente=None, modelo=MODELO):
        self.gasto, self.modelo = gasto, modelo
        self._cliente = cliente

    @property
    def cliente(self):
        if self._cliente is None:
            import anthropic
            with open(RUTA_CLAVES, encoding="utf-8") as f:
                claves = json.load(f)
            cabeceras = {"anthropic-workspace-id": claves["workspace_id"]} if claves.get("workspace_id") else None
            self._cliente = anthropic.Anthropic(api_key=claves["api_key"], max_retries=0, default_headers=cabeceras)
        return self._cliente

    def _preguntar(self, foto, pregunta, esquema, plazo=None):
        if not self.gasto.queda():
            raise SinIA("tope diario de %.2f $ alcanzado" % self.gasto.tope)
        tipo, datos = reducir(foto)
        contenido = [{"type": "image", "source": {"type": "base64", "media_type": tipo,
                                                  "data": base64.standard_b64encode(datos).decode("ascii")}},
                     {"type": "text", "text": pregunta}]
        try:
            respuesta = self.cliente.with_options(timeout=PLAZO_SEG if plazo is None else plazo.espera()).messages.create(
                model=self.modelo, max_tokens=8192,
                output_config={"effort": "low", "format": {"type": "json_schema", "schema": esquema}},
                messages=[{"role": "user", "content": contenido}])
        except Exception as error:  # noqa: B902
            raise SinIA("%s: %s" % (type(error).__name__, str(error)[:200]))
        uso = respuesta.usage
        self.gasto.sumar((uso.input_tokens * PRECIO_POR_MILLON[0] + uso.output_tokens * PRECIO_POR_MILLON[1]) / 1e6)
        if respuesta.stop_reason == "refusal":
            raise SinIA("la IA no ha querido leerla")
        try:
            return json.loads(next(b.text for b in respuesta.content if b.type == "text"))
        except (StopIteration, ValueError):
            raise SinIA("respuesta que no es el JSON pedido")

def _con_conocidos(nombres):
    nombres = sorted({n for n in nombres if n})[:400]
    return ("Si es uno de estos productos que ya usa la familia, pon exactamente ese nombre: %s."
            % "; ".join(nombres)) if nombres else ""


class Lectores:
    """Primero Gemini; si falla, Claude (si hay clave). Cada resultado dice con quién se leyó («leido_con»)."""

    def __init__(self, lectores, log=None, reloj=time.monotonic):
        self.lectores = [l for l in lectores if l is not None]
        self.log = log
        self.reloj = reloj

    def _primero_que_conteste(self, foto, pregunta, esquema):
        errores = []
        plazo = Plazo(PLAZO_TOTAL_SEG, self.reloj)
        for lector in self.lectores:
            if plazo.queda() <= 0:
                errores.append("%s: sin tiempo (plazo de %d s)" % (lector.nombre, PLAZO_TOTAL_SEG))
                break
            try:
                datos = lector._preguntar(foto, pregunta, esquema, plazo)
                datos["leido_con"] = lector.nombre
                return datos
            except SinIA as error:
                errores.append(str(error))
                if self.log:
                    self.log.warning("lectura con %s: %s", lector.nombre, error)
        raise SinIA(" | ".join(errores) or "no hay ninguna IA configurada")

    def leer_lista(self, foto, conocidos=()):
        datos = self._primero_que_conteste(foto, PREGUNTA_LISTA % (_con_conocidos(conocidos), ", ".join(UNIDADES)),
                                           ESQUEMA_LISTA)
        return {"articulos": [a for a in datos.get("articulos") or [] if str(a.get("texto") or "").strip()],
                "leido_con": datos["leido_con"]}

    def leer_ticket(self, foto, conocidos=(), texto_ocr=None):
        pregunta = PREGUNTA_TICKET % _con_conocidos(conocidos)
        if texto_ocr:
            pregunta += "\nTexto que el móvil leyó del ticket (puede tener errores): " + texto_ocr[:6000]
        return comprobar_ticket(self._primero_que_conteste(foto, pregunta, ESQUEMA_TICKET))


def lectores_de_este_pc(gasto, log=None):
    """Gemini y, de respaldo, Claude si existe su clave."""
    claude = Lector(gasto) if RUTA_CLAVES and os.path.exists(RUTA_CLAVES) else None
    return Lectores([LectorGemini(), claude], log)


def comprobar_ticket(datos):
    """Añade «cuadra»: si la suma de las líneas (importe − descuento) coincide con el total (±0,05 €)."""
    suma = round(sum(float(l.get("importe") or 0) - float(l.get("descuento") or 0) for l in datos.get("lineas") or []), 2)
    total = datos.get("total")
    datos["suma_lineas"] = suma
    datos["cuadra"] = total is not None and abs(suma - float(total)) <= 0.05
    return datos
