"""Assemble an unsigned Mosaico/Cobalt test APK from compiled inputs."""

import argparse
import re
import shutil
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_STORED, ZipFile, ZipInfo

DEX = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex")
FACTORY = b"Lbr/com/mosaicotv/CobaltComponentFactory;"
CONTROLLER = b"/helbermoura2/cobalt-script@hx4/t.js?v="
COBALT_ACTIVITY = b"Ldev/cobalt/app/MainActivity;"


def dex_payload(archive, class_name):
    entries = [name for name in archive.namelist() if DEX.fullmatch(name)]
    expected = ["classes.dex", *(f"classes{i}.dex" for i in range(2, len(entries) + 1))]
    if not entries or sorted(entries) != sorted(expected):
        raise ValueError("Sequência de arquivos DEX ausente ou inválida.")
    if not any(class_name in archive.read(name) for name in expected):
        raise ValueError(f"Classe ausente no executável: {class_name.decode()}")
    return expected


def add_entries(output, archive, mapping):
    for original, target in mapping:
        if target in output.namelist():
            if archive.read(original) != output.read(target):
                raise ValueError(f"Colisão no APK: {target}")
            continue
        entry = ZipInfo(target)
        entry.compress_type = archive.getinfo(original).compress_type
        if target.endswith(".so") or target == "resources.arsc":
            entry.compress_type = ZIP_STORED
        with archive.open(original) as source, output.open(entry, "w") as dest:
            shutil.copyfileobj(source, dest)


def assemble(resources, mosaico, cobalt, destination):
    m_dex = dex_payload(mosaico, FACTORY)
    c_dex = dex_payload(cobalt, COBALT_ACTIVITY)
    manifest = resources.read("AndroidManifest.xml")
    if b"CobaltComponentFactory" not in manifest and "CobaltComponentFactory".encode("utf-16le") not in manifest:
        raise ValueError("O manifesto binário ainda não referencia CobaltComponentFactory.")
    resources.getinfo("resources.arsc")
    native = "lib/armeabi-v7a/libchrobalt.so"
    if CONTROLLER not in cobalt.read(native):
        raise ValueError("A biblioteca ARM não contém o controlador do TT Voltar.")
    mosaico.getinfo("lib/armeabi-v7a/libffmpegJNI.so")

    with ZipFile(destination, "w") as out:
        add_entries(out, resources, (
            (name, name) for name in resources.namelist()
            if not name.endswith("/") and
            (name in ("AndroidManifest.xml", "resources.arsc") or name.startswith("res/"))
        ))
        add_entries(out, mosaico, ((name, name) for name in m_dex))
        add_entries(out, cobalt, ((name, f"assets/mosaico-cobalt/{name}") for name in c_dex))
        for source in (mosaico, cobalt):
            add_entries(out, source, (
                (name, name) for name in source.namelist()
                if not name.endswith("/") and name.startswith(("assets/", "lib/armeabi-v7a/"))
            ))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for argument in ("resources", "mosaico", "cobalt", "output"):
        parser.add_argument(argument, type=Path)
    args = parser.parse_args()
    if args.output.resolve() in {args.resources.resolve(), args.mosaico.resolve(), args.cobalt.resolve()}:
        parser.error("O APK de saída deve ser diferente dos APKs de entrada.")
    with TemporaryDirectory(dir=args.output.parent) as directory:
        temporary = Path(directory) / "candidate.apk"
        with ZipFile(args.resources) as resources, ZipFile(args.mosaico) as mosaico, ZipFile(args.cobalt) as cobalt:
            assemble(resources, mosaico, cobalt, temporary)
        temporary.replace(args.output)


if __name__ == "__main__":
    main()
