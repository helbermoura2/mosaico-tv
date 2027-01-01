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

## TizenTube Cobalt (embutido, beta220/beta22)

O botão YouTube da home e a emergência em tela cheia abrem o
TizenTube Cobalt v2.0.2 (reisxd/TizenTubeCobalt), cliente
YouTube TV sem propaganda sobre o runtime Cobalt do Google,
embutido no módulo `:cobalt` como binário oficial pinado por
SHA-256 e baixado/conferido no build, sem APK separado e sem
segundo ícone:

- `cobalt-arm.apk` (TV, armeabi-v7a), SHA-256
  `ff90c6e85c37246b809cca80282910509782c1384eccfbb6066da3b497dd9fd2`;
- `cobalt-arm64.apk` (celular, arm64-v8a), SHA-256
  `0e8a9cffc77a08cd116d38e262c3e9d7f261ba2093b5b2d2ef905f509c99133c`;
- origem: https://github.com/reisxd/TizenTubeCobalt/releases/tag/v2.0.2

Licenças que acompanham o binário:

- **BSD-3-Clause** (Chromium/Cobalt e o repositório
  TizenTubeCobalt): redistribuição com o aviso de copyright,
  a lista de condições e a isenção de garantia; sem endosso
  pelos nomes dos detentores. Texto completo em
  https://opensource.org/license/bsd-3-clause e no repositório
  de origem acima.
- **Apache License 2.0** (partes do Cobalt, AndroidX, Kotlin
  e bibliotecas cliente do Play Services embutidas no
  binário): http://www.apache.org/licenses/LICENSE-2.0
- **GPL-3.0** (userscript do TizenTube, a parte que remove
  propaganda e adiciona SponsorBlock, buscado em tempo de
  execução no CDN jsDelivr pelo runtime): o Mosaico já é
  distribuído sob GPL-3.0 (LICENSE na raiz) e a fonte
  correspondente do userscript está no projeto TizenTube
  (https://github.com/reisxd/TizenTube).

O APK oficial não traz arquivos LICENSE/NOTICE dentro dele;
estes avisos são a entrada correspondente do Mosaico para o
binário embutido. Ferramentas de build pinadas por SHA-256
no módulo `:cobalt` (não entram no APK): Apktool 2.11.1
(Apache-2.0) e dex2jar 2.4 (Apache-2.0).
