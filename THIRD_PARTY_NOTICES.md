# Third-party notices

Mosaico TV bundles the following third-party components:

## NextLib Media3 Extensions (FFmpeg decoders)

- Artifact: `io.github.anilbeesetti:nextlib-media3ext:1.7.1-0.9.0`
  (Maven Central), paired with AndroidX Media3 1.7.1.
- Project: https://github.com/anilbeesetti/nextlib
- The artifact declares the **GNU General Public License v3.0**
  (https://www.gnu.org/licenses/gpl-3.0.html) in its POM. The
  corresponding source code is available from the project above.
- It bundles FFmpeg (https://ffmpeg.org) native libraries
  (`libavcodec`, `libavutil`, `libswresample`, `libswscale`) providing
  software decoders for, among others: AC-3, E-AC-3, DTS, MP2/MP3,
  AAC, Opus, Vorbis, FLAC, ALAC, TrueHD (audio) and H.264, H.265/HEVC,
  VP8, VP9, MPEG-1/2 (video). FFmpeg is licensed under the LGPL 2.1+
  (and GPL for some optional parts); see https://ffmpeg.org/legal.html
  for the exact terms and source availability.

## AndroidX Media3

- Artifacts: `androidx.media3:media3-exoplayer`, `-hls`, `-dash` 1.7.1.
- License: Apache License 2.0
  (https://www.apache.org/licenses/LICENSE-2.0).
- Project: https://github.com/androidx/media

## ZXing Core

- Artifact: `com.google.zxing:core:3.5.3`, used to generate QR codes locally.
- License: Apache License 2.0
  (https://www.apache.org/licenses/LICENSE-2.0).
- Project: https://github.com/zxing/zxing

Codec names such as Dolby, DTS and others are trademarks of their
respective owners; no affiliation or endorsement is implied.

## MeeTube TV (embutido, beta124)

O modo "MeeTube sem anúncio dentro do Mosaico (com L)" embute o
MeeTube TV 2.1.6 standard (yashoncode/meetube-tv), vendorizado no
módulo `:meetube`: núcleo Java do player, container adaptado da
MainActivity upstream e assets web gerados pelo build dele.
Licença GPL-3.0-only (LICENSE na raiz); com ele embutido, o
Mosaico inteiro é distribuído sob GPL-3.0. Fora do recorte:
legacy, MeeTune, updater (checagem desligada), downloads offline,
cards/rows da home, backup em arquivo,
PiP/background audio e busca por voz.

O Mosaico Mobile também embute o mesmo MeeTube TV 2.1.6 no
módulo `:meetube` desde a beta13 (motor das lives do YouTube e
página do botão YouTube da home), sob a mesma licença
GPL-3.0-only; com ele embutido, o Mosaico Mobile inteiro é
distribuído sob GPL-3.0, sem APK separado do MeeTube.
