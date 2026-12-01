#!/usr/bin/env python3
"""Escribe publicado/version.json para el APK de una versión nueva.

La app lo consulta para saber si hay una actualización: compara versionCode con la instalada, baja
el APK de "apk" y lo instala solo si su SHA-256 coincide con "sha256".

Uso:  python3 publicado/publicar_version.py publicado/Guarani-al-dia-X.Y.apk "Novedad 1" "Novedad 2" ...
"""
import datetime, hashlib, json, os, re, subprocess, sys

REPO = "parizeliseo/SIU-GUARANI-PUBLICO"
apk = sys.argv[1]
novedades = sys.argv[2:]
gradle = open(os.path.join(os.path.dirname(__file__), "..", "app-android", "app", "build.gradle.kts"), encoding="utf-8").read()
code = int(re.search(r"versionCode\s*=\s*(\d+)", gradle).group(1))
name = re.search(r'versionName\s*=\s*"([^"]+)"', gradle).group(1)
datos = open(apk, "rb").read()
v = {
    "versionCode": code,
    "versionName": name,
    "apk": f"https://raw.githubusercontent.com/{REPO}/main/publicado/{os.path.basename(apk)}",
    "sha256": hashlib.sha256(datos).hexdigest(),
    "tamano": len(datos),
    "fecha": datetime.date.today().isoformat(),
    "novedades": novedades,
}
destino = os.path.join(os.path.dirname(__file__), "version.json")
with open(destino, "w", encoding="utf-8") as f:
    json.dump(v, f, ensure_ascii=False, indent=1)
    f.write("\n")
print(json.dumps(v, ensure_ascii=False, indent=1))
