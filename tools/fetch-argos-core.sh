#!/bin/sh
# Materializa external/Monitor-Global na ref fixada em argos-core.pin,
# do mesmo jeito qué o CI faz (checkout do Monitor-Global antes do
# Gradle). Uso: sh tools/fetch-argos-core.sh
# O repo e público: não precisa de token. external/ está no .gitignore
# e não e submodule — nada aqui entra em commit do Mosaico.
set -eu
cd "$(dirname "$0")/.."

ref=$(sed -n 's/^ref=//p' argos-core.pin | tr -d ' \r')
case "$ref" in
  *[!0-9a-f]*|'')
    echo "argos-core.pin: ref inválida (esperado SHA completo): $ref" >&2
    exit 1 ;;
esac
if [ "${#ref}" -ne 40 ]; then
  echo "argos-core.pin: ref deve ter 40 caracteres: $ref" >&2
  exit 1
fi

dest=external/Monitor-Global
if [ -e "$dest" ] && [ ! -d "$dest/.git" ]; then
  echo "$dest existe e não e um checkout git; remova-o e rode de novo." >&2
  exit 1
fi
if [ ! -d "$dest/.git" ]; then
  mkdir -p external
  git init -q "$dest"
  git -C "$dest" remote add origin https://github.com/helbermoura2/Monitor-Global.git
fi
git -C "$dest" fetch -q --depth 1 origin "$ref"
git -C "$dest" checkout -q --detach FETCH_HEAD
echo "android-core do Argos em $dest @ $ref"
