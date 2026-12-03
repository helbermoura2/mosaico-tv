#!/usr/bin/env bash
set -euo pipefail
if [[ $# -ne 3 ]]; then
    echo "Uso: $0 mosaico-compilado.apk tt-voltar-arm.apk pasta-de-saida" >&2
    exit 2
fi
mosaico="$(realpath "$1")"
cobalt="$(realpath "$2")"
mkdir -p "$3"
out="$(realpath "$3")"
scripts="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Defina ANDROID_SDK_ROOT ou ANDROID_HOME}}"
tools="$sdk/build-tools/35.0.0"
work="$(mktemp -d "$out/cobalt.XXXXXX")"
trap 'rm -rf "$work"' EXIT

"$tools/aapt2" convert --output-format proto -o "$work/mosaico.apk" "$mosaico"
"$tools/aapt2" convert --output-format proto -o "$work/cobalt.apk" "$cobalt"
python3 "$scripts/merge-manifest.py" "$work/cobalt.apk" "$work/mosaico.apk" \
    "$work/combined.apk" "$work/manifest.apk" --merge-resources
"$tools/aapt2" convert --output-format binary -o "$work/resources.apk" "$work/manifest.apk"
python3 "$scripts/empacotar-cobalt.py" "$work/resources.apk" "$mosaico" "$cobalt" "$work/unaligned.apk"
"$tools/zipalign" -P 16 -f 4 "$work/unaligned.apk" "$work/MosaicoTV-cobalt-teste-sem-assinatura.apk"
mv "$work/MosaicoTV-cobalt-teste-sem-assinatura.apk" "$out/"
