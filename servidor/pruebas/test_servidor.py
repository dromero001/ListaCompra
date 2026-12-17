# -*- coding: utf-8 -*-
import os
import sys

import pytest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import almacen as mod_almacen  # noqa: E402
import lectura  # noqa: E402
import servidor  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402


class LectorFalso:
    def __init__(self):
        self.conocidos = None

    def leer_lista(self, foto, conocidos=()):
        self.conocidos = list(conocidos)
        return {"articulos": [{"texto": "leche de la mía", "nombre": "Leche", "cantidad": None, "unidad": None,
                               "nota": None}]}

    def leer_ticket(self, foto, conocidos=(), texto_ocr=None):
        return lectura.comprobar_ticket({"tienda": {"nombre": "Super Ejemplo Centro", "cadena": "Super Ejemplo", "direccion": None,
                                                    "nif": None},
                                         "fecha": "2026-12-16", "hora": "10:00", "total": 3.5,
                                         "lineas": [{"texto": "LCH SEMI", "cantidad": 2, "unidad": "ud",
                                                     "precio_unitario": 1, "importe": 2, "descuento": 0,
                                                     "generico": "Leche", "concreto": "Leche semidesnatada"},
                                                    {"texto": "PAN", "cantidad": 1, "unidad": "ud",
                                                     "precio_unitario": 1.6, "importe": 1.6, "descuento": 0.1,
                                                     "generico": "Pan", "concreto": "Barra de pan"}]})


@pytest.fixture
def entorno(tmp_path, monkeypatch):
    monkeypatch.setattr(servidor, "DATOS", str(tmp_path))
    alm = mod_almacen.Almacen(str(tmp_path / "db.sqlite"))
    lector = LectorFalso()
    cliente = TestClient(servidor.crear_app(alm, lector))
    token = cliente.post("/api/emparejar", json={"codigo": alm.nueva_invitacion(), "nombre": "Prueba"}).json()["token"]
    return alm, lector, cliente, {"Authorization": "Bearer " + token}


def test_salud_sin_token(entorno):
    _, _, cliente, _ = entorno
    assert cliente.get("/api/salud").json()["ok"] is True


def test_invitacion_de_un_solo_uso(entorno):
    alm, _, cliente, _ = entorno
    codigo = alm.nueva_invitacion()
    assert cliente.post("/api/emparejar", json={"codigo": codigo, "nombre": "A"}).status_code == 200
    assert cliente.post("/api/emparejar", json={"codigo": codigo, "nombre": "B"}).status_code == 403
    assert cliente.post("/api/emparejar", json={"codigo": "inventado", "nombre": "C"}).status_code == 403


def test_invitacion_caducada(tmp_path):
    alm = mod_almacen.Almacen(str(tmp_path / "db.sqlite"))
    codigo = alm.nueva_invitacion(ahora=1000)
    assert alm.emparejar(codigo, "X", ahora=1000 + 8 * 86400) is None


def test_sync_necesita_token(entorno):
    _, _, cliente, _ = entorno
    assert cliente.post("/api/sync", json={"desde": 0, "cambios": []}).status_code == 401
    assert cliente.post("/api/sync", json={"desde": 0, "cambios": []},
                        headers={"Authorization": "Bearer malo"}).status_code == 401


def test_sync_entre_dos_moviles_y_gana_el_mas_reciente(entorno):
    alm, _, cliente, cab = entorno
    cab2 = {"Authorization": "Bearer " + alm.emparejar(alm.nueva_invitacion(), "Otro")}
    r = cliente.post("/api/sync", headers=cab, json={"desde": 0, "cambios": [
        {"tipo": "articulo", "id": "a1", "datos": {"texto": "leche"}, "actualizado": 100}]}).json()
    assert r["seq"] == 1
    # el otro móvil lo recibe
    r2 = cliente.post("/api/sync", headers=cab2, json={"desde": 0, "cambios": []}).json()
    assert [c["datos"]["texto"] for c in r2["cambios"]] == ["leche"]
    # un cambio más viejo no pisa al nuevo
    cliente.post("/api/sync", headers=cab2, json={"desde": r2["seq"], "cambios": [
        {"tipo": "articulo", "id": "a1", "datos": {"texto": "VIEJO"}, "actualizado": 50}]})
    assert alm.registros("articulo")["a1"]["texto"] == "leche"
    # uno más nuevo sí, y se borra
    r3 = cliente.post("/api/sync", headers=cab2, json={"desde": r2["seq"], "cambios": [
        {"tipo": "articulo", "id": "a1", "datos": {"texto": "leche sin lactosa"}, "actualizado": 200,
         "borrado": True}]}).json()
    assert r3["cambios"][-1]["borrado"] is True
    assert "a1" not in alm.registros("articulo")
    # tipos desconocidos se ignoran
    cliente.post("/api/sync", headers=cab, json={"desde": 0, "cambios": [{"tipo": "raro", "id": "x", "datos": {}}]})
    assert alm.registros("raro") == {}


def test_leer_lista_pasa_los_productos_conocidos(entorno):
    alm, lector, cliente, cab = entorno
    cliente.post("/api/sync", headers=cab, json={"desde": 0, "cambios": [
        {"tipo": "producto", "id": "p1", "datos": {"nombre": "Leche"}, "actualizado": 1}]})
    r = cliente.post("/api/leer-lista", headers=cab, files={"foto": ("l.jpg", b"jpg", "image/jpeg")}).json()
    assert r["articulos"][0]["nombre"] == "Leche"
    assert lector.conocidos == ["Leche"]


def test_leer_ticket_comprueba_el_total(entorno):
    _, _, cliente, cab = entorno
    r = cliente.post("/api/leer-ticket", headers=cab, files={"foto": ("t.jpg", b"jpg", "image/jpeg")}).json()
    assert r["suma_lineas"] == 3.5 and r["cuadra"] is True


def test_gasto_con_tope(tmp_path):
    gasto = lectura.Gasto(str(tmp_path / "g.json"), tope=0.5)
    assert gasto.queda()
    gasto.sumar(0.6)
    assert not gasto.queda()
    with pytest.raises(lectura.SinIA):
        lectura.Lector(gasto, cliente=object())._preguntar(b"", "x", {})


def test_copia(tmp_path):
    alm = mod_almacen.Almacen(str(tmp_path / "db.sqlite"))
    alm.sincronizar(0, [{"tipo": "tienda", "id": "t", "datos": {"nombre": "Tienda Ejemplo"}, "actualizado": 1}])
    alm.copia(str(tmp_path / "copias" / "c.db"))
    assert mod_almacen.Almacen(str(tmp_path / "copias" / "c.db")).registros("tienda")["t"]["nombre"] == "Tienda Ejemplo"


def test_esquema_para_gemini():
    g = lectura.esquema_gemini(lectura.ESQUEMA_LISTA)
    art = g["properties"]["articulos"]["items"]
    assert g["type"] == "OBJECT" and art["type"] == "OBJECT"
    assert art["properties"]["cantidad"] == {"type": "NUMBER", "nullable": True}
    assert art["properties"]["unidad"]["nullable"] is True and None not in art["properties"]["unidad"]["enum"]
    assert "additionalProperties" not in art


class _Falla:
    nombre = "Gemini"

    def _preguntar(self, *a):
        raise lectura.SinIA("sin cuota")


class _Contesta:
    nombre = "Claude"

    def _preguntar(self, *a):
        return {"articulos": [{"texto": "pan", "nombre": "Pan", "cantidad": None, "unidad": None, "nota": None}]}


def test_si_gemini_falla_lee_claude():
    r = lectura.Lectores([_Falla(), _Contesta()]).leer_lista(b"x")
    assert r["leido_con"] == "Claude" and r["articulos"][0]["nombre"] == "Pan"
    with pytest.raises(lectura.SinIA):
        lectura.Lectores([_Falla()]).leer_lista(b"x")
