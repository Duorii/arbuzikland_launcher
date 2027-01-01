#!/usr/bin/env python3
"""Собирает моды для входа с других лаунчеров: .zip, .mrpack, установщик и сам мод.

    python3 downloads/source/pack.py client-mod/build/libs/arbuzik-client-0.2.0.jar ../arbuzikland-website/site/download

Остальные моды качаются с Modrinth по хешам из списка ниже. Нужен JDK 21 (javac).
После выпуска: версия в site/js/config.js, в ArbuzikGate (config.yml → client-version)
и в plugins/HandShaker/mod-lists/mods-required.yml на сервере.
"""
import hashlib, io, json, pathlib, re, subprocess, sys, tempfile, urllib.request, zipfile

CDN = "https://cdn.modrinth.com/data/"
FABRIC_LOADER = "0.20.1"
# (файл, ссылка, sha512, обязательный). Необязательный попадает только в .mrpack.
MODS = [
    ("fabric-api-0.141.7+1.21.11.jar", "P7dR8mSH/versions/aBAd8A8F/fabric-api-0.141.7%2B1.21.11.jar",
     "23758d496268e905b228311dd61fe1c5409323f5ae703d618bce47f50553d1bd882aec218a831079ebf98702646a5f1e12a2c50746a6a1e04c0ddccd8f267487", True),
    ("hand-shaker-fabric-7.0.1-1.21-s.jar", "pdGDkQiy/versions/jMuV9ydH/hand-shaker-fabric-7.0.1-1.21-s.jar",
     "82c6dd5e6ae9eaaf74493937b6958a479376eeab64982d9515a396038db9623fbc22a02664f9a8a68141163a868ba898137a222463291e8e35c63f07e2fecd96", True),
    ("handlib-1.21.11-0.0.2.jar", "5fYSeoOc/versions/b87kshIP/handlib-1.21.11-0.0.2.jar",
     "3102139df459e8433bc8aeee01d43dca7e9da4668cf73301010744ab093029854e1a0a73871ed204c12068eca560d04d9733fe7e41db6f8939f066ba0e389062", True),
    ("plasmovoice-fabric-1.21.11-2.2.1.jar", "1bZhdhsH/versions/y1tjWXYx/plasmovoice-fabric-1.21.11-2.2.1.jar",
     "3b7f9e3d1bdb99c4a18206b0e9ecc77719119c5e589605c2bbc4e5a2c0a583b95f72866f5e526ca7cc88e4c510d1375bbe7d1f2383eeffc977b46b1ff073da49", False),
]
README = """Arbuzik Land • Minecraft Java 1.21.11

1. Установи Fabric Loader 0.18.1 или новее для Minecraft 1.21.11 через https://fabricmc.net/use/installer/ и выбери Java 21.
2. Открой папку игры выбранного профиля и перемести туда папку mods из архива. Старый arbuzik-client удали: двух версий сразу быть не должно.
3. Запусти профиль Fabric и подключись к play.arbuzikland.fun.

Arbuzik Land Client {version} • https://arbuzikland.fun/#mods
Fabric API 0.141.7 • https://modrinth.com/mod/fabric-api
HandShaker 7.0.1 • https://modrinth.com/mod/hand-shaker
HandLib 0.0.2 • https://modrinth.com/mod/handlib

По желанию: Plasmo Voice 2.2.1, чтобы говорить голосом и слышать пластинки • https://modrinth.com/plugin/plasmo-voice
HandShaker сообщает серверу сведения об установленных модах для проверки сборки.
"""


def make_zip(files):
    """Одинаковый вход даёт одинаковый файл: дата внутри архива постоянная."""
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for name, data in files:
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type, info.external_attr = zipfile.ZIP_DEFLATED, 0o644 << 16
            z.writestr(info, data)
    return out.getvalue()


def main():
    jar, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    version = re.fullmatch(r"arbuzik-client-(\d+\.\d+\.\d+)\.jar", jar.name)[1]
    client = jar.read_bytes()
    bundle, index = [("mods/" + jar.name, client)], []
    for name, path, sha512, required in MODS:
        data = urllib.request.urlopen(CDN + path).read()
        if hashlib.sha512(data).hexdigest() != sha512:
            sys.exit(f"Не совпал хеш: {name}")
        if required:
            bundle.append(("mods/" + name, data))
        index.append({"path": "mods/" + name,
                      "hashes": {"sha1": hashlib.sha1(data).hexdigest(), "sha512": sha512},
                      "env": {"client": "required" if required else "optional", "server": "unsupported"},
                      "downloads": [CDN + path], "fileSize": len(data)})
    pack = {"formatVersion": 1, "game": "minecraft", "versionId": version, "name": "Arbuzik Land",
            "summary": "Моды для входа на сервер Arbuzik Land: Minecraft 1.21.11, Fabric", "files": index,
            "dependencies": {"minecraft": "1.21.11", "fabric-loader": FABRIC_LOADER}}
    archive = make_zip(bundle + [("README.txt", README.format(version=version).encode())])

    source = pathlib.Path(__file__).with_name("Setup.java")
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac", "--release", "21", "-encoding", "UTF-8", "-d", tmp, source], check=True)
        setup = make_zip([("META-INF/MANIFEST.MF", b"Manifest-Version: 1.0\nMain-Class: Setup\n\n"),
                          ("Setup.class", pathlib.Path(tmp, "Setup.class").read_bytes()),
                          ("bundle.zip", archive)])

    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("arbuzik-client-*.jar"):
        old.unlink()
    (out / jar.name).write_bytes(client)
    (out / "Arbuzik-Client-1.21.11.zip").write_bytes(archive)
    (out / "Arbuzik-Mods-Setup-1.21.11.jar").write_bytes(setup)
    (out / "ArbuzikLand-1.21.11.mrpack").write_bytes(make_zip(
        [("modrinth.index.json", json.dumps(pack, ensure_ascii=False, indent=2).encode()),
         ("overrides/mods/" + jar.name, client)]))


main()
