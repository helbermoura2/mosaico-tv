# android-core do Argos no Mosaico (Fase 1)

A tarja oficial do Argos vem do `android-core` do Monitor-Global,
consumido como projeto Gradle `:argos-core`
(`external/Monitor-Global/android-core`, ver `settings.gradle`).
Só o `android-core` entra no build; o resto do Monitor-Global, não.
Sem AAR/Maven (autenticação de leitura) e sem copiar código
(divergência a cada ajuste da tarja).

## Sem submodule, sem gitlink

`external/` **não** e submodule: está no `.gitignore` e nenhum
ponteiro gitlink e versionado. Quem materializa o checkout e:

- **CI**: os workflows de validação e assinatura fazem checkout de
  `helbermoura2/Monitor-Global` em `external/Monitor-Global` na ref
  lida de `argos-core.pin`, antes do Gradle, e passam
  `-PmosaicoRequireArgosCore=true`. Com a flag e sem o core, a
  configuração do Gradle falha nomeando a causa — build oficial
  nunca sai com a tarja reserva em silêncio.
- **Local**: `sh tools/fetch-argos-core.sh` (repo público, sem
  token). Sem rodar isso, o app compila com a tarja reserva da
  Fase 0, avisa no log e não anuncia a capacidade da tarja oficial.

## Atualizar o core

Trocar o `ref=` de `argos-core.pin` pelo SHA completo do commit
novo do Monitor-Global, num commit/PR normal do Mosaico. Nunca nome
de branch: branch anda sozinha e o build deixa de ser reproduzivel.
Nenhum workflow precisa ser editado para bump de core.

Ref atual: head da PR Monitor-Global #894 (branch
`feat/argos-mosaico-fase1-core-tarja`). Depois do merge dela, trocar
pelo SHA do commit correspondente na `main`.

## Requisitos do hospedeiro (já atendidos aqui)

- Raiz do Mosaico declara `com.android.library` 8.7.3 (`apply
  false`): o `build.gradle` do core declara o plugin sem versão,
  como no `android-tv` do Monitor-Global.
- `coreLibraryDesugaringEnabled true` +
  `desugar_jdk_libs:2.1.5` no app (cobre o `java.time` do core).
- minSdk do core é 24, igual ao do Mosaico — sem override de
  manifesto.
