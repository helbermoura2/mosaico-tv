#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
target="$repo_dir/app/.ffmpeg"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Defina ANDROID_HOME ou ANDROID_SDK_ROOT}}"
ndk="$sdk/ndk/27.2.12479018"
[[ -d "$ndk" ]] || { echo "Instale o Android NDK 27.2.12479018." >&2; exit 1; }

work="$(mktemp -d "$repo_dir/app/.ffmpeg.XXXXXX")"
trap 'rm -rf "$work"' EXIT
curl --fail --location --retry 3 \
    https://codeload.github.com/androidx/media/tar.gz/refs/tags/1.6.1 -o "$work/media.tar.gz"
curl --fail --location --retry 3 \
    https://ffmpeg.org/releases/ffmpeg-6.0.1.tar.xz -o "$work/ffmpeg.tar.xz"
(
    cd "$work"
    sha256sum --check <<'CHECKSUMS'
122111698575dd2abdf8d9fe9b8b2b85ee6ec35918c75f1fee26b5f7030127af  media.tar.gz
9b16b8731d78e596b4be0d720428ca42df642bb2d78342881ff7f5bc29fc9623  ffmpeg.tar.xz
CHECKSUMS
)
tar -xzf "$work/media.tar.gz" -C "$work" \
    media-1.6.1/LICENSE media-1.6.1/libraries/decoder_ffmpeg/src/main
module="$work/media-1.6.1/libraries/decoder_ffmpeg/src/main"
tar -xJf "$work/ffmpeg.tar.xz" -C "$module/jni"
mv "$module/jni/ffmpeg-6.0.1" "$module/jni/ffmpeg"

# Media3 1.6.1 maps all MPEG layers to "mp3" by default.
# FFmpeg's native MPEG Layer II decoder is registered separately.
library="$module/java/androidx/media3/decoder/ffmpeg/FfmpegLibrary.java"
sed -i '/case MimeTypes.AUDIO_MPEG_L2:/{N;s/case MimeTypes.AUDIO_MPEG_L2:\n        return "mp3";/  return "mp3";\n      case MimeTypes.AUDIO_MPEG_L2:\n        return "mp2";/;}' "$library"

(
    cd "$module/jni"
    bash build_ffmpeg.sh "$module" "$ndk" linux-x86_64 24 aac ac3 eac3 mp2 mp3
)
mkdir -p "$module/assets/licenses" "$(dirname "$target")"
cp "$work/media-1.6.1/LICENSE" "$module/assets/licenses/Media3-Apache-2.0.txt"
cp "$module/jni/ffmpeg/COPYING.LGPLv2.1" "$module/assets/licenses/FFmpeg-LGPL-2.1.txt"
rm -rf "$target"
mv "$module" "$target"
