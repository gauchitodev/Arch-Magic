#!/usr/bin/env python3
"""Lector chico de .dex (sin dependencias) para estudiar el SystemUI sin descompilar todo.

    python3 -I dex.py APK clases REGEX        clases cuyo nombre coincide (con su padre)
    python3 -I dex.py APK miembros REGEX      campos y métodos de esas clases
    python3 -I dex.py APK quien-llama REGEX   métodos que llaman a un método "Lclase;->nombre(params)ret"
    python3 -I dex.py APK quien-usa-texto REGEX   métodos que cargan un texto (const-string)
    python3 -I dex.py APK quien-usa-campo REGEX   métodos que leen/escriben un campo "Lclase;->nombre:tipo"
    python3 -I dex.py APK hay METODO [METODO...]   dice si existe cada "Lclase;->nombre(params)ret"

El APK puede ser .apk/.zip (lee todos los classesN.dex) o un .dex suelto.
Los nombres van en formato de dex: Lcom/android/systemui/Foo;  (las regex se aplican sobre eso).
"""
import re
import struct
import sys
import zipfile

ACC = [(0x1, "public"), (0x2, "private"), (0x4, "protected"), (0x8, "static"),
       (0x10, "final"), (0x400, "abstract"), (0x100, "native")]


def uleb(b, o):
    r = s = 0
    while True:
        x = b[o]
        o += 1
        r |= (x & 0x7F) << s
        if x < 0x80:
            return r, o
        s += 7


class Dex:
    def __init__(self, datos, nombre):
        self.b = b = datos
        self.nombre = nombre
        if b[:3] != b"dex":
            raise ValueError(nombre + ": no es dex")
        (self.ns, self.os_, self.nt, self.ot, self.np, self.op, self.nf, self.of,
         self.nm, self.om, self.nc, self.oc) = struct.unpack_from("<12I", b, 0x38)
        self._str = {}

    def s(self, i):
        v = self._str.get(i)
        if v is None:
            off = struct.unpack_from("<I", self.b, self.os_ + 4 * i)[0]
            _, o = uleb(self.b, off)
            fin = self.b.index(b"\0", o)
            v = self.b[o:fin].decode("utf-8", "replace")
            self._str[i] = v
        return v

    def t(self, i):
        return self.s(struct.unpack_from("<I", self.b, self.ot + 4 * i)[0])

    def proto(self, i):
        _shorty, ret, poff = struct.unpack_from("<3I", self.b, self.op + 12 * i)
        params = []
        if poff:
            n = struct.unpack_from("<I", self.b, poff)[0]
            params = [self.t(x) for x in struct.unpack_from("<%dH" % n, self.b, poff + 4)]
        return "(" + "".join(params) + ")" + self.t(ret)

    def metodo(self, i):
        c, p, n = struct.unpack_from("<HHI", self.b, self.om + 8 * i)
        return self.t(c) + "->" + self.s(n) + self.proto(p)

    def campo(self, i):
        c, ty, n = struct.unpack_from("<HHI", self.b, self.of + 8 * i)
        return self.t(c) + "->" + self.s(n) + ":" + self.t(ty)

    def clases(self):
        for k in range(self.nc):
            (ci, acc, sup, ioff, _src, _ann, doff, _sv) = struct.unpack_from("<8I", self.b, self.oc + 32 * k)
            yield k, ci, acc, sup, ioff, doff

    def interfaces(self, ioff):
        if not ioff:
            return []
        n = struct.unpack_from("<I", self.b, ioff)[0]
        return [self.t(x) for x in struct.unpack_from("<%dH" % n, self.b, ioff + 4)]

    def datos_clase(self, doff):
        """Devuelve (campos, metodos) con (indice, acceso, code_off)."""
        if not doff:
            return [], []
        b = self.b
        o = doff
        sf, o = uleb(b, o)
        inf, o = uleb(b, o)
        dm, o = uleb(b, o)
        vm, o = uleb(b, o)
        campos, metodos = [], []
        for cant in (sf, inf):
            idx = 0
            for _ in range(cant):
                d, o = uleb(b, o)
                a, o = uleb(b, o)
                idx += d
                campos.append((idx, a))
        for cant in (dm, vm):
            idx = 0
            for _ in range(cant):
                d, o = uleb(b, o)
                a, o = uleb(b, o)
                c, o = uleb(b, o)
                idx += d
                metodos.append((idx, a, c))
        return campos, metodos


# Ancho (en unidades de 16 bits) de cada código de operación de Dalvik.
ANCHO = [1] * 256
for op, w in [(0x02, 2), (0x03, 3), (0x05, 2), (0x06, 3), (0x08, 2), (0x09, 3), (0x13, 2), (0x14, 3),
              (0x15, 2), (0x16, 2), (0x17, 3), (0x18, 5), (0x19, 2), (0x1a, 2), (0x1b, 3), (0x1c, 2),
              (0x1f, 2), (0x20, 2), (0x22, 2), (0x23, 2), (0x24, 3), (0x25, 3), (0x26, 3), (0x29, 2),
              (0x2a, 3), (0x2b, 3), (0x2c, 3), (0xfa, 4), (0xfb, 4), (0xfc, 3), (0xfd, 3), (0xfe, 2),
              (0xff, 2)]:
    ANCHO[op] = w
for a, z, w in [(0x2d, 0x31, 2), (0x32, 0x3d, 2), (0x44, 0x51, 2), (0x52, 0x5f, 2), (0x60, 0x6d, 2),
                (0x6e, 0x72, 3), (0x74, 0x78, 3), (0x90, 0xaf, 2), (0xd0, 0xe2, 2)]:
    for op in range(a, z + 1):
        ANCHO[op] = w
INVOCA = set(range(0x6e, 0x73)) | set(range(0x74, 0x79)) | {0xfa, 0xfb}
CAMPO = set(range(0x52, 0x6e))


def recorrer(dex, code_off):
    """Genera (op, indice) de las instrucciones que referencian métodos, textos o campos."""
    b = dex.b
    n = struct.unpack_from("<I", b, code_off + 12)[0]
    base = code_off + 16
    u = struct.unpack_from("<%dH" % n, b, base)
    i = 0
    while i < n:
        x = u[i]
        op = x & 0xFF
        if op == 0 and x != 0:  # tablas (switch / datos de arreglo)
            if x == 0x100:
                i += u[i + 1] * 2 + 4
            elif x == 0x200:
                i += u[i + 1] * 4 + 2
            elif x == 0x300:
                ancho = u[i + 1]
                cant = u[i + 2] | (u[i + 3] << 16)
                i += (cant * ancho + 1) // 2 + 4
            else:
                i += 1
            continue
        if op in INVOCA:
            yield "m", u[i + 1]
        elif op == 0x1a:
            yield "s", u[i + 1]
        elif op == 0x1b:
            yield "s", u[i + 1] | (u[i + 2] << 16)
        elif op in CAMPO:
            yield "f", u[i + 1]
        i += ANCHO[op]


def abrir(ruta):
    if ruta.endswith(".dex"):
        with open(ruta, "rb") as f:
            return [Dex(f.read(), ruta)]
    z = zipfile.ZipFile(ruta)
    nombres = sorted((n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)),
                     key=lambda n: int(re.sub(r"\D", "", n) or 1))
    return [Dex(z.read(n), n) for n in nombres]


def acceso(a):
    return " ".join(p for bit, p in ACC if a & bit)


def main():
    if len(sys.argv) < 4:
        print(__doc__)
        sys.exit(2)
    ruta, orden = sys.argv[1], sys.argv[2]
    args = sys.argv[3:]
    dexes = abrir(ruta)
    if orden == "hay":
        buscados = set(args)
        vistos = set()
        for d in dexes:
            for _k, ci, _acc, _sup, _io, doff in d.clases():
                _c, ms = d.datos_clase(doff)
                for idx, _a, _co in ms:
                    m = d.metodo(idx)
                    if m in buscados:
                        vistos.add(m)
        for m in args:
            print(("SI " if m in vistos else "NO ") + m)
        sys.exit(0 if vistos == buscados else 1)
    rx = re.compile(args[0])
    if orden in ("clases", "miembros"):
        for d in dexes:
            for _k, ci, acc, sup, ioff, doff in d.clases():
                nom = d.t(ci)
                if not rx.search(nom):
                    continue
                padre = d.t(sup) if sup != 0xFFFFFFFF else "-"
                ifs = d.interfaces(ioff)
                print("%s %s extends %s%s  [%s]" % (acceso(acc), nom, padre,
                      (" implements " + ", ".join(ifs)) if ifs else "", d.nombre))
                if orden == "miembros":
                    cs, ms = d.datos_clase(doff)
                    for idx, a in cs:
                        print("    campo  %-22s %s" % (acceso(a), d.campo(idx).split("->", 1)[1]))
                    for idx, a, _co in ms:
                        print("    metodo %-22s %s" % (acceso(a), d.metodo(idx).split("->", 1)[1]))
        return
    tipo = {"quien-llama": "m", "quien-usa-texto": "s", "quien-usa-campo": "f"}.get(orden)
    if not tipo:
        print(__doc__)
        sys.exit(2)
    for d in dexes:
        # Primero los índices que coinciden en este dex (rápido), después recorrer el código.
        if tipo == "m":
            ok = {i for i in range(d.nm) if rx.search(d.metodo(i))}
            nombre = d.metodo
        elif tipo == "s":
            ok = {i for i in range(d.ns) if rx.search(d.s(i))}
            nombre = d.s
        else:
            ok = {i for i in range(d.nf) if rx.search(d.campo(i))}
            nombre = d.campo
        if not ok:
            continue
        for _k, _ci, _acc, _sup, _io, doff in d.clases():
            _c, ms = d.datos_clase(doff)
            for idx, _a, co in ms:
                if not co:
                    continue
                hits = {i for t, i in recorrer(d, co) if t == tipo and i in ok}
                for h in sorted(hits):
                    print("%s  <=  %s" % (nombre(h), d.metodo(idx)))


if __name__ == "__main__":
    main()
