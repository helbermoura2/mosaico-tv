#!/usr/bin/env python3
"""Renomeia o pacote do APK do Cobalt antes do empacotamento no Mosaico.

O APK do Cobalt HX 0.4.1 tem pacote io.gh.reisxd.tizentube.cobah3 e declara o
FileProvider com autoridade io.gh.reisxd.tizentube.cobah3.fileprovider.
Essa mesma autoridade ja pertence ao aplicativo Cobalt standalone instalado
na TV, e o Android nao permite dois apps com a mesma autoridade de provider
("Can't install because provider name ... is already used by ...").

A beta39 nao tinha esse conflito porque o Cobalt usado nela tinha o pacote
renomeado para back04 (autoridade io.gh.reisxd.tizentube.back04.fileprovider).

Este script renomeia o pacote do APK do Cobalt de cobah3 para back04, como
na beta39. A troca tem o mesmo tamanho (6 caracteres -> 6 caracteres), entao
o manifesto binario (AXML, strings em UTF-16LE) continua valido sem
recalcular nenhum deslocamento. Verificado: a string do pacote so aparece
no AndroidManifest.xml (2 ocorrencias: atributo package e autoridade do
FileProvider); nao aparece nos arquivos DEX nem no resources.arsc.

Uso: python3 scripts/renomear-cobalt.py <cobalt.apk> <saida.apk>
"""

import sys
import zipfile

ANTIGO = "io.gh.reisxd.tizentube.cobah3"
NOVO = "io.gh.reisxd.tizentube.back04"

assert len(ANTIGO) == len(NOVO), "a troca precisa ter o mesmo tamanho"


def main() -> None:
    entrada, saida = sys.argv[1], sys.argv[2]
    antigo_utf16 = ANTIGO.encode("utf-16-le")
    novo_utf16 = NOVO.encode("utf-16-le")
    antigo_utf8 = ANTIGO.encode("utf-8")
    novo_utf8 = NOVO.encode("utf-8")

    with zipfile.ZipFile(entrada) as zin:
        infos = zin.infolist()
        conteudos = {}
        for info in infos:
            data = zin.read(info.filename)
            n16 = data.count(antigo_utf16)
            n8 = data.count(antigo_utf8)
            if n16 or n8:
                print(f"{info.filename}: {n16} ocorrencia(s) UTF-16LE, "
                      f"{n8} ocorrencia(s) UTF-8 -> renomeando")
                data = data.replace(antigo_utf16, novo_utf16)
                data = data.replace(antigo_utf8, novo_utf8)
            conteudos[info.filename] = (info, data)

    with zipfile.ZipFile(saida, "w", zipfile.ZIP_DEFLATED) as zout:
        for filename, (info, data) in conteudos.items():
            zout.writestr(info, data)

    print(f"OK: {entrada} -> {saida} ({ANTIGO} -> {NOVO})")


if __name__ == "__main__":
    main()
