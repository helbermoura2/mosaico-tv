# Mosaico TV

Aplicativo nativo para Google TV, Android TV e Fire TV. O aplicativo abre na Home, com atalhos para canais, favoritos, mosaico, listas e configurações. Continue assistindo retoma o último canal ou mosaico. As fileiras de favoritos e recentes abrem os canais direto em tela cheia. Pelo controle remoto, você pode navegar pelos favoritos de todas as listas ou abrir um mosaico com 2, 3 ou 4 canais.

## Código, APKs e mídia

- [Código Android](app/src/main) — implementação atual do aplicativo e recursos visuais.
- [APKs e pacotes de instalação](distribuicao) — versões arquivadas e a [2.1.0 estável](distribuicao/MosaicoTV-2.1.0.apk), com o loop dourado nativo de quatro segundos. O APK de teste da animação também está arquivado. O manifesto em `distribuicao/latest.json` registra a versão distribuída.
- [Identidade visual e vídeos](midia) — logo dourado em PNG e todas as prévias de animação exportadas, inclusive a [prévia de quatro segundos baseada no storyboard](midia/MosaicoTV-logo-referencia-em-movimento.mp4). Os vídeos são renderizações de referência.

## O que foi implementado

- Importação e atualização de várias listas M3U/M3U8, busca, logos de canais e favoritos com ordem editável.
- Home com favoritos, recentes, retomada de reprodução e acesso ao atualizador. Navegador em três colunas com lista, canais e prévia.
- Player Media3 com barra de ações em uma fileira, troca de canais pelo controle, reconexão automática e tela ativa durante o vídeo.
- Mosaico de até quatro canais de listas diferentes, com formatos alternativos, áudio seguindo o foco, destaque do quadro selecionado e retorno ao mosaico após ampliar um canal.
- Logo dourado no ícone e no banner. O vídeo do logo roda uma vez na abertura e em loop na Home.
- Atualizador no próprio aplicativo com verificação de integridade e assinatura. As instalações existentes consultam a branch `mosaico-tv` do repositório `cena-downloads`.

## Instalação e uso

1. Ative a depuração nas opções do desenvolvedor da TCL ou do Fire TV Stick. No computador, conecte-se com o ADB e confirme a autorização exibida na TV. Execute `adb install -r distribuicao/MosaicoTV-2.1.0.apk`.
2. Abra **Mosaico TV**, escolha **Adicionar lista** e importe cada URL M3U/M3U8 com um nome. Depois, escolha um canal. Para importar mais listas durante a reprodução, pressione **OK** e abra **Configurações → Minhas listas → Adicionar lista**.
3. Para favoritar o canal em reprodução, pressione **OK → Favoritar**. Também dá para segurar **OK** sobre um canal no seletor. Em **OK → Favoritos**, os canais de todas as listas aparecem juntos. Depois de abrir um canal pelos favoritos, use **←/→** para avançar e voltar nessa coleção.
4. Para ativar o mosaico, pressione **OK → Mosaico** e escolha **2 canais**, **3 canais** ou **4 canais**. Em cada quadro, escolha uma lista ou **Favoritos**. Para o arranjo 2 + 1 + 1, use a primeira lista em dois quadros e as outras em um quadro cada.
5. No mosaico, as setas movem o foco e o áudio. Em formatos com um quadro maior, o canal em foco ocupa esse destaque. Pressione **OK** para abrir o quadro em tela cheia e **Voltar** para restaurar o mosaico. Segure **OK** para abrir as ações do quadro. Em tela cheia fora do mosaico, **Voltar** com a barra fechada abre Canais com a prévia atual. Pressione **Voltar** em Canais para ir à Home. No mosaico, **Voltar** com a barra fechada abre a Home. Escolha **Continuar assistindo** para retomar o canal ou o mosaico. Os canais dos demais quadros ficam salvos e só voltam a reproduzir quando o mosaico é aberto.

No Fire TV, as opções do desenvolvedor podem ser exibidas pressionando **OK** sete vezes sobre o nome do dispositivo em **Configurações → Meu Fire TV → Sobre**. Com a depuração ADB ligada, use `adb connect IP_DO_FIRE_TV:5555` a partir de um computador na mesma rede. Se a TCL exibir **Depuração sem fio** com um código, use primeiro `adb pair IP:PORTA_DE_PAREAMENTO` e depois `adb connect IP:PORTA_DE_DEPURACAO`, conforme a tela da TV.

O aplicativo salva localmente as listas, os favoritos e os canais do mosaico. Use listas com canais aos quais você tem acesso. O limite simultâneo de cada conta e a capacidade de decodificação do aparelho determinam quantos canais podem tocar juntos. Comece com os canais em HD ou SD, quando disponíveis.

Esta versão importa listas por URL, inclusive links M3U gerados pelo provedor. A reprodução usa Media3 para streams HTTP(S). O app prioriza o decodificador nativo e usa FFmpeg para faixas AAC, AC-3, E-AC-3, MP2 e MP3 quando necessário.

A barra do player tem uma fileira de ações e rola na horizontal conforme o foco. Ela fecha após cinco segundos sem interação. Cada tecla reinicia a contagem. Use **Voltar** para fechar a barra na hora. As opções abertas em **Canais**, **Configurações** ou **Mosaico** ficam disponíveis até você concluir ou voltar.

Use **OK → Anterior** ou **OK → Próximo** para trocar de canal na lista atual. Em tela cheia, use também as setas **←/→** ou **CH+/CH−**. No mosaico, **CH+/CH−** atua no quadro selecionado. Se você abriu o canal por **Favoritos**, a troca percorre essa coleção.

O seletor de canais e a barra do player exibem os logos informados pelo campo `tvg-logo` das listas M3U. Para listas já cadastradas, use **Configurações → Minhas listas → [nome da lista] → Atualizar canais**. Quando a imagem estiver ausente ou indisponível, o app mostra as iniciais do canal.

## Navegar pelos canais

Abra **Canais** na Home ou no player. À esquerda, selecione uma lista, **Recentes** ou **Favoritos**. No meio, filtre os canais e pressione **OK** sobre um canal para assistir à prévia à direita. Pressione **OK** de novo nesse canal ou use **Assistir em tela cheia**. Se tiver aberto o navegador a partir de um quadro do mosaico, a seleção é aplicada àquele quadro. **Voltar** retorna à Home. A borda dourada identifica a coluna em foco. O marcador › indica a lista aberta.

Em **Favoritos**, use **Editar ordem**, escolha o canal e depois a posição de destino. A ordem fica salva na Home e na lista de favoritos.

Segure **OK** sobre um canal para editar o nome e o país. Na Home, segure **OK** sobre o cartão do favorito para abrir a edição. O país aparece junto ao canal e pode ser usado na busca.

**Canais** abre em **Favoritos**. Use **Recolher listas** para dar mais espaço à coluna de canais. Use **Mostrar listas** ou pressione **←** na coluna de canais para reabrir o painel.

## Formatos do mosaico

Para dois canais, escolha lado a lado, empilhados ou um quadro maior. Para três, escolha o destaque em cima, embaixo, à esquerda ou à direita. Para quatro, use a grade 2 × 2.

## Recuperação da reprodução

Durante a reprodução o app mantém a tela ligada. Se a transmissão encerrar, ficar carregando por muito tempo ou tiver um erro de conexão, o app tenta reconectar. Se as tentativas falharem, pressione **OK** no canal para tentar de novo.

## Atualização dentro do aplicativo

Pelo botão **Atualizar** na Home ou em **Configurações → Atualizar aplicativo**, o Mosaico TV consulta o canal de publicação embutido no APK. Se houver uma versão mais nova, o app baixa e verifica o arquivo e abre o instalador da TV. A TV pede confirmação e pode solicitar permissão para instalar aplicativos.

O canal padrão está na branch de distribuição `mosaico-tv` de `helbermoura2/cena-downloads`. Para publicar uma versão, adicione o APK assinado (com nome versionado) e atualize `latest.json` no mesmo commit. Para usar outro canal em uma compilação, passe `-PmosaicoUpdateFeedUrl` com a URL HTTPS completa do manifesto.

```json
{
  "versionCode": 13,
  "versionName": "1.3.0",
  "apkUrl": "https://raw.githubusercontent.com/helbermoura2/cena-downloads/mosaico-tv/MosaicoTV-1.3.0.apk",
  "sha256": "<SHA-256 do APK em 64 caracteres hexadecimais>"
}
```

Use HTTPS para o manifesto e para o APK, aumente o `versionCode` a cada versão e preserve o identificador e a chave de assinatura da versão que será atualizada. O app verifica o hash, o identificador, a versão e o certificado de assinatura antes de chamar o instalador.

## Compilação

Abra este diretório no Android Studio ou use Gradle 8.9 com JDK 17 ou 21 e Android SDK 35 (plataforma e Build Tools 35.0.0).

Em Linux x86-64, prepare o decodificador com Android NDK 27.2.12479018 e CMake 3.22.1. O script baixa os fontes fixados do [Media3 1.6.1](https://github.com/androidx/media/tree/1.6.1/libraries/decoder_ffmpeg) e do [FFmpeg 6.0.1](https://ffmpeg.org/releases/ffmpeg-6.0.1.tar.xz), compila para ARM e x86 (32 e 64 bits) e inclui as licenças no APK.

```sh
sdkmanager 'ndk;27.2.12479018' 'cmake;3.22.1'
./scripts/preparar-codecs.sh
gradle :app:assembleDebug
```

O APK de teste sai em `app/build/outputs/apk/debug/app-debug.apk`.

## Assinatura pelo GitHub Actions

Na branch `main`, execute **Actions → Assinar APK do Mosaico TV → Run workflow**. Baixe o artefato **MosaicoTV-assinado**. A execução confere a assinatura contra o certificado do APK 1.8.0. A publicação no atualizador é uma etapa separada.

O segredo `MOSAICO_SIGNING_KEYSTORE` contém o arquivo de assinatura existente codificado em Base64. Guarde uma cópia separada em um cofre criptografado sob seu controle.


### Retorno à versão estável pelo atualizador

O APK original da 2.1.0 está arquivado em `distribuicao/MosaicoTV-2.1.0.apk`. Para voltar ao comportamento dessa versão em TVs que receberam um APK experimental, execute o workflow de assinatura com `rollback_version_code` maior que o da última versão distribuída. Ele recompila o código arquivado da 2.1.0 com o mesmo identificador e certificado e verifica o novo código de versão. Publique o APK recompilado e atualize o manifesto com seu novo código e hash. O Android poderá instalar por cima e manter os dados do app.


### YouTube experimental

A aba YouTube na Home tem busca por texto, atalhos para notícias ao vivo e resultados selecionáveis pelo controle remoto. Ela reproduz vídeos e transmissões públicas dentro do Mosaico TV. O código usa [NewPipeExtractor v0.27.1](https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.1) para obter o fluxo de mídia e Media3 para reproduzi-lo. A compatibilidade varia conforme o conteúdo e o serviço. Conta Google, inscrições, SponsorBlock e reprodução simultânea com IPTV ainda não fazem parte deste protótipo.

O código do Mosaico TV nesta versão é licenciado sob [GPL-3.0](LICENSE). Ao publicar o APK experimental, publique o código-fonte correspondente à compilação, com os scripts e as referências das dependências usadas.
