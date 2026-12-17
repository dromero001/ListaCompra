# -*- coding: utf-8 -*-
"""Almacén del servidor de ListaCompra (SQLite).

El servidor no conoce el detalle de cada tipo de dato: guarda REGISTROS (tipo, id, datos en JSON, actualizado,
borrado) y los reparte entre los móviles de la familia.

Sincronización: cada registro guardado recibe un número de orden (`seq`) creciente. Un móvil manda sus cambios y el
último `seq` que conoce, y recibe todo lo que cambió después. Si dos móviles cambian lo mismo, gana el cambio con el
`actualizado` (milisegundos) más reciente.
"""
import json
import os
import secrets
import sqlite3
import threading
import time

TIPOS = ("tienda", "producto", "expresion", "lista", "articulo", "ticket", "linea", "alias")


class Almacen:
    def __init__(self, ruta):
        self.ruta = ruta
        os.makedirs(os.path.dirname(os.path.abspath(ruta)), exist_ok=True)
        self._cerrojo = threading.Lock()
        with self._con() as c:
            c.executescript("""
                CREATE TABLE IF NOT EXISTS registros (
                    tipo TEXT NOT NULL, id TEXT NOT NULL, datos TEXT NOT NULL, actualizado INTEGER NOT NULL,
                    borrado INTEGER NOT NULL DEFAULT 0, seq INTEGER NOT NULL, autor TEXT,
                    PRIMARY KEY (tipo, id));
                CREATE INDEX IF NOT EXISTS registros_seq ON registros(seq);
                CREATE TABLE IF NOT EXISTS dispositivos (
                    token TEXT PRIMARY KEY, nombre TEXT NOT NULL, creado INTEGER NOT NULL, visto INTEGER);
                CREATE TABLE IF NOT EXISTS invitaciones (
                    codigo TEXT PRIMARY KEY, creado INTEGER NOT NULL, usado INTEGER);
            """)

    def _con(self):
        con = sqlite3.connect(self.ruta, timeout=30)
        con.execute("PRAGMA journal_mode=WAL")
        return con

    # ---------- dispositivos ----------
    def nueva_invitacion(self, ahora=None):
        """Código de un solo uso para emparejar un móvil (va en el QR)."""
        codigo = secrets.token_urlsafe(18)
        with self._cerrojo, self._con() as c:
            c.execute("INSERT INTO invitaciones (codigo, creado) VALUES (?, ?)", (codigo, int(ahora or time.time())))
        return codigo

    def emparejar(self, codigo, nombre, ahora=None, validez_seg=7 * 86400):
        """Token permanente del móvil a cambio de una invitación sin usar y vigente; None si no vale."""
        ahora = int(ahora or time.time())
        with self._cerrojo, self._con() as c:
            fila = c.execute("SELECT creado, usado FROM invitaciones WHERE codigo = ?", (codigo,)).fetchone()
            if fila is None or fila[1] is not None or ahora - fila[0] > validez_seg:
                return None
            token = secrets.token_urlsafe(32)
            c.execute("UPDATE invitaciones SET usado = ? WHERE codigo = ?", (ahora, codigo))
            c.execute("INSERT INTO dispositivos (token, nombre, creado) VALUES (?, ?, ?)",
                      (token, (nombre or "móvil")[:60], ahora))
        return token

    def dispositivo(self, token):
        """Nombre del móvil de ese token, o None."""
        if not token:
            return None
        with self._con() as c:
            fila = c.execute("SELECT nombre FROM dispositivos WHERE token = ?", (token,)).fetchone()
            if fila:
                c.execute("UPDATE dispositivos SET visto = ? WHERE token = ?", (int(time.time()), token))
        return fila[0] if fila else None

    def dispositivos(self):
        with self._con() as c:
            return [{"nombre": n, "creado": cr, "visto": v}
                    for n, cr, v in c.execute("SELECT nombre, creado, visto FROM dispositivos ORDER BY creado")]

    # ---------- sincronización ----------
    def sincronizar(self, desde, cambios, autor=None):
        """Aplica los cambios del móvil y devuelve (seq actual, cambios posteriores a `desde`)."""
        aplicados = 0
        with self._cerrojo, self._con() as c:
            seq = c.execute("SELECT COALESCE(MAX(seq), 0) FROM registros").fetchone()[0]
            for cambio in cambios or []:
                tipo, ident = str(cambio.get("tipo") or ""), str(cambio.get("id") or "")
                if tipo not in TIPOS or not ident:
                    continue
                actualizado = int(cambio.get("actualizado") or 0)
                fila = c.execute("SELECT actualizado FROM registros WHERE tipo = ? AND id = ?",
                                 (tipo, ident)).fetchone()
                if fila is not None and fila[0] > actualizado:
                    continue  # ya hay uno más reciente
                seq += 1
                c.execute("INSERT OR REPLACE INTO registros (tipo, id, datos, actualizado, borrado, seq, autor) "
                          "VALUES (?, ?, ?, ?, ?, ?, ?)",
                          (tipo, ident, json.dumps(cambio.get("datos") or {}, ensure_ascii=False), actualizado,
                           1 if cambio.get("borrado") else 0, seq, autor))
                aplicados += 1
            filas = c.execute("SELECT tipo, id, datos, actualizado, borrado, seq FROM registros WHERE seq > ? "
                              "ORDER BY seq", (int(desde or 0),)).fetchall()
        salida = [{"tipo": t, "id": i, "datos": json.loads(d), "actualizado": a, "borrado": bool(b), "seq": s}
                  for t, i, d, a, b, s in filas]
        return seq, salida, aplicados

    def registros(self, tipo, con_borrados=False):
        """{id: datos} de un tipo (para la lectura con IA: tiendas, alias y productos conocidos)."""
        with self._con() as c:
            filas = c.execute("SELECT id, datos, borrado FROM registros WHERE tipo = ?", (tipo,)).fetchall()
        return {i: json.loads(d) for i, d, b in filas if con_borrados or not b}

    def copia(self, destino):
        """Copia de seguridad coherente de la base (sqlite backup)."""
        os.makedirs(os.path.dirname(os.path.abspath(destino)), exist_ok=True)
        with self._con() as origen, sqlite3.connect(destino) as copia:
            origen.backup(copia)
