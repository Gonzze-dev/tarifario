#!/usr/bin/env python3
"""
Simula un viaje en la versión de prueba de Remis, sin moverse de casa.

Le manda un recorrido al celular y le da la orden de arrancarlo (adb shell am start).
El taxímetro mide la simulación igual que el GPS real.

Ejemplos:
  python tools/simular_viaje.py                          # ruta del centro, 30 km/h, parada de 6 min
  python tools/simular_viaje.py --kmh 40 --parada 800:60 --corte 1500:40 --ruido 8
  python tools/simular_viaje.py --sin-paradas --terminar # recorre y termina el viaje solo
  python tools/simular_viaje.py --ruta tools/rutas/mia.json
  python tools/simular_viaje.py --terminar-ahora         # termina el viaje en curso
  python tools/simular_viaje.py --bajar-registros registros/   # trae los CSV del registro GPS

Formato de una ruta (JSON):
  {"nombre": "...", "puntos": [[lat, lon], ...], "kmh": 30, "ruidoM": 4, "precisionM": 5,
   "paradas": [{"enMetros": 1300, "segundos": 360}], "cortes": [{"enMetros": 1500, "segundos": 40}],
   "terminarAlFinal": false, "semilla": 1}
"""
import argparse
import base64
import json
import os
import pathlib
import shutil
import subprocess
import sys

PAQUETE = "com.remis.taximetro.debug"
ACTIVIDAD = f"{PAQUETE}/com.remis.taximetro.MainActivity"
ACCION_SIMULAR = "com.remis.taximetro.SIMULAR"
ACCION_TERMINAR = "com.remis.taximetro.TERMINAR"
CARPETA_CELULAR = f"/sdcard/Android/data/{PAQUETE}/files"
AQUI = pathlib.Path(__file__).resolve().parent
RUTA_POR_DEFECTO = AQUI.parent / "app" / "src" / "debug" / "assets" / "rutas" / "centro.json"


def buscar_adb() -> str:
    en_path = shutil.which("adb")
    if en_path:
        return en_path
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    candidatos = []
    if sdk:
        candidatos.append(pathlib.Path(sdk))
    if os.environ.get("LOCALAPPDATA"):
        candidatos.append(pathlib.Path(os.environ["LOCALAPPDATA"]) / "Android" / "Sdk")
    for base in candidatos:
        for nombre in ("adb.exe", "adb"):
            ruta = base / "platform-tools" / nombre
            if ruta.exists():
                return str(ruta)
    sys.exit("No encuentro adb. Instalá las platform-tools del SDK de Android o ponelas en el PATH.")


def pausa(texto: str) -> dict:
    """'1300:360' -> {"enMetros": 1300, "segundos": 360}"""
    try:
        metros, segundos = texto.split(":")
        return {"enMetros": float(metros), "segundos": int(segundos)}
    except ValueError:
        raise argparse.ArgumentTypeError(f"'{texto}' no tiene la forma METROS:SEGUNDOS (por ejemplo 800:60)")


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--ruta", type=pathlib.Path, default=RUTA_POR_DEFECTO, help="archivo JSON con el recorrido")
    p.add_argument("--kmh", type=float, help="velocidad (km/h)")
    p.add_argument("--parada", type=pausa, action="append", metavar="METROS:SEGUNDOS",
                   help="quedarse quieto en ese punto del recorrido (se puede repetir)")
    p.add_argument("--sin-paradas", action="store_true", help="sacar las paradas que traiga la ruta")
    p.add_argument("--corte", type=pausa, action="append", metavar="METROS:SEGUNDOS",
                   help="cortar la señal GPS en ese punto, sin dejar de andar (se puede repetir)")
    p.add_argument("--ruido", type=float, help="temblor del GPS en metros")
    p.add_argument("--precision", type=float, help="precisión que informa el GPS en metros")
    p.add_argument("--semilla", type=int, help="cambia el ruido aleatorio")
    p.add_argument("--terminar", action="store_true", help="terminar el viaje al llegar al final")
    p.add_argument("--dispositivo", "-s", help="número de serie de adb, si hay más de un celular conectado")
    p.add_argument("--terminar-ahora", action="store_true", help="solo terminar el viaje en curso")
    p.add_argument("--bajar-registros", type=pathlib.Path, metavar="CARPETA",
                   help="solo copiar a la PC los registros GPS (CSV)")
    args = p.parse_args()

    adb_base = [buscar_adb()] + (["-s", args.dispositivo] if args.dispositivo else [])

    def adb(*partes: str) -> None:
        subprocess.run(adb_base + list(partes), check=True)

    if args.bajar_registros:
        args.bajar_registros.mkdir(parents=True, exist_ok=True)
        adb("pull", f"{CARPETA_CELULAR}/registros/.", str(args.bajar_registros))
        print(f"Registros copiados en {args.bajar_registros}")
        return

    if args.terminar_ahora:
        adb("shell", "am", "start", "-n", ACTIVIDAD, "-a", ACCION_TERMINAR)
        print("Orden de terminar enviada.")
        return

    ruta = json.loads(args.ruta.read_text(encoding="utf-8"))
    if args.kmh is not None:
        ruta["kmh"] = args.kmh
    if args.sin_paradas:
        ruta["paradas"] = []
    if args.parada:
        ruta["paradas"] = ruta.get("paradas", []) + args.parada
    if args.corte:
        ruta["cortes"] = ruta.get("cortes", []) + args.corte
    if args.ruido is not None:
        ruta["ruidoM"] = args.ruido
    if args.precision is not None:
        ruta["precisionM"] = args.precision
    if args.semilla is not None:
        ruta["semilla"] = args.semilla
    if args.terminar:
        ruta["terminarAlFinal"] = True

    # La ruta va dentro de la orden, en base64: la app no puede leer archivos que adb copia a su carpeta.
    ruta64 = base64.b64encode(json.dumps(ruta, ensure_ascii=False).encode("utf-8")).decode("ascii")
    adb("shell", "am", "start", "-n", ACTIVIDAD, "-a", ACCION_SIMULAR, "--es", "ruta64", ruta64)

    paradas = ", ".join(f"{x['segundos']} s en {x['enMetros']:.0f} m" for x in ruta.get("paradas", [])) or "ninguna"
    cortes = ", ".join(f"{x['segundos']} s en {x['enMetros']:.0f} m" for x in ruta.get("cortes", [])) or "ninguno"
    print(f"Simulando '{ruta.get('nombre', 'simulado')}' a {ruta.get('kmh', 30)} km/h, "
          f"ruido {ruta.get('ruidoM', 0)} m. Paradas: {paradas}. Cortes: {cortes}.")


if __name__ == "__main__":
    main()
