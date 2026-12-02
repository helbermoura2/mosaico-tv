#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
target="$PWD/.sabr"
[[ ! -e "$target" ]] || exit 0
work=$(mktemp -d "$PWD/.sabr.XXXXXX")
trap 'rm -rf "$work"' EXIT

fetch() {
    local repo="$1" revision="$2" destination="$3"
    shift 3
    mkdir -p "$destination"
    curl --fail --silent --show-error --location --retry 2 \
        "https://codeload.github.com/yuliskov/$repo/tar.gz/$revision" |
        tar -xz -C "$destination" --strip-components=1 --wildcards "$@"
}
fetch SmartTube 674aca9b36b4c58aa29d68006d00d98122a9120f "$work/SmartTube" \
    '*/LICENSE' '*/exoplayer-amzn-2.10.6/LICENSE' '*/exoplayer-amzn-2.10.6/library/core/src/main/*' \
    '*/exoplayer-amzn-2.10.6/library/sabr/src/main/*' \
    '*/common/src/main/java/*/SabrLiveHeadFetcher.java'
fetch SharedModules 3ba376dd50714984705314680d9a28a24c06a96d "$work/SharedModules" \
    '*/LICENSE' '*/constants.gradle' '*/sharedutils/src/main/*' '*/commons-io-2.8.0/src/main/*' \
    '*/j2v8/LICENSE.txt' '*/j2v8/src/main/java/*' '*/j2v8/src/main/jniLibs/*'
fetch MediaServiceCore 04c8dff1c433a31590953d3e667ab62cb978bb84 "$work/MediaServiceCore" \
    '*/LICENSE' '*/youtubeapi/src/main/*' '*/mediaserviceinterfaces/src/main/*'
mkdir -p "$work/licenses/sabr"
cp "$work/SmartTube/LICENSE" "$work/licenses/sabr/SmartTube.txt"
cp "$work/SmartTube/exoplayer-amzn-2.10.6/LICENSE" "$work/licenses/sabr/ExoPlayer-Apache-2.0.txt"
cp "$work/SharedModules/LICENSE" "$work/licenses/sabr/SharedModules.txt"
cp "$work/SharedModules/j2v8/LICENSE.txt" "$work/licenses/sabr/J2V8.txt"
cp "$work/MediaServiceCore/LICENSE" "$work/licenses/sabr/MediaServiceCore.txt"
mv "$work" "$target"
