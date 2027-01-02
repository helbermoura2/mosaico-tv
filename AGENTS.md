# Mosaico TV — regras do projeto

App Android TV (Java) do Helber: home "mosaico vivo", canais IPTV e
internacionais, mosaico de 2/3/4 telas e o "L" do Argos Orbis dentro do
app. O catálogo e o snapshot de lives vêm do repo `IPTV-Stream-Lab`; o
núcleo das tarjas vem do `Monitor-Global`, fixado em `argos-core.pin`.
Ele testa num Fire TV Stick 4K Max (2ª geração, 2 GB de RAM), não na TV:
toda decisão de performance é desenhada para esse teto.

## Regras firmadas pelo Helber

- Sempre o máximo, nunca o mínimo. Visual sempre premium e sempre
  animado enquanto está na tela; um pulinho só não é animação. Ícones,
  botões, transições, números e letras vivos em toda a interface.
- Demo do app real antes de implementar visual novo; inventar nada.
  Melhorar acabamento e animação sem trocar estrutura, conteúdo nem
  resumir informação real.
- Olhar minuciosamente tudo em volta do que ele apontou antes de
  corrigir — foto, vídeo, código e repositório antes de perguntar.
  Causa raiz com evidência antes da correção, e corrigir a classe do
  erro com teste de regressão, não só o sintoma. Conferir os irmãos
  (mosaico 2/3/4, fullscreen, overlay) em toda correção de layout.
- Nada pago: ferramentas e tiers gratuitos apenas; nunca vincular
  billing. Nunca expor tokens, chaves ou segredos em chat ou arquivos.
- Comunicação e textos do app em português (pt-BR).

## Identidade e comportamento que não se mexem

- Logo oficial dourado do Mosaico, nunca marca inventada. Na home
  do Fire TV, app fora da Appstore aparece pelo ícone quadrado
  embutido no APK com faixas cinzas nas laterais — o
  `android:banner` (PNG 1280×720 com o logo oficial, `banner-src/`)
  é do leanback e a home do Fire não o usa (beta143 provou: banner
  novo, ícone igual ao da primeira versão). Ícone e roundIcon são
  `@mipmap/ic_launcher_oficial`: conjunto padrão por densidade
  (48/72/96/144/192 + nodpi 512) gerado no build a partir do logo
  oficial, nome novo para não cair no cache do launcher; nunca um
  PNG único gigante em drawable-nodpi como ícone. Se mesmo assim o
  Fire mostrar o ícone antigo, é cache do launcher: reiniciar o
  Stick ou limpar o cache dele, não trocar o logo. Sem molduras
  de TV em lugar nenhum; mosaico na tela toda, sem cabeçalho/logo/botões
  na função mosaico (só a dica inferior volta no controle). Na home,
  cabeçalho/rodapé em overlay que some e volta no controle.
- Fundo preto OLED puro (#000000) numa cor só, inclusive a
  abertura: logo oficial transparente animado nativamente sobre
  preto puro, sem vídeo de fundo cinza, sem retângulo de outro
  preto e sem canal/home visível ou tocando antes de a abertura
  terminar — a prévia da home só nasce depois dela (beta145,
  vídeo dele: dois pretos e canal vazando atrás do logo).
  windowBackground do tema também é preto puro. Home com Continuar assistindo/Retomar vivo e cards
  preenchidos com a imagem do canal (thumbnail oficial da live; logo
  grande só como reserva; imagem inventada nunca).
- Mosaico é só vídeo: sem rádio.
- Canais em seção separada, 3 colunas (listas, canais, player); Voltar
  assistindo retorna às 3 colunas; a tela reabre na lista do canal que
  está tocando, com ele focado. Segurar Voltar por mais de 1 segundo em
  Canais vai direto à pesquisa.
- Setas laterais esquerda/direita trocam qualquer canal (IPTV,
  internacionais, favoritos), inclusive com o L aberto, sem sair para o
  launcher.
- Display de troca de canal no canto superior esquerdo, só na troca,
  com selo de resolução (SD/HD/Full HD/4K), resolução e codecs — selo
  sempre honesto.
- Mosaico de 2/3/4 telas decodifica em 720p para ficar fluido no Fire
  Stick; qualidade cheia de volta no fullscreen.

## Canais e snapshot

- Canal internacional só por sinal oficial (YouTube ou HLS da emissora);
  restream pirata não entra. Exceção decidida por ele: CNN Portugal fica
  como está, sem reabrir.
- O app guarda o canal, não o link da live: o snapshot do
  `IPTV-Stream-Lab` resolve a live atual a cada ciclo (~5 min) e o app
  relê a cada 10 min. Catálogo nunca cai em silêncio: snapshot vazio ou
  velho não apaga canal nem live conhecida.
- Botão YouTube da home abre direto o MeeTube sem anúncio embutido
  no Mosaico com L (beta124 provada no Stick; beta125 tirou a
  escolha em Configurações, o oficial/app separado/app da TV dessa
  rota e o sufixo antigo do nome da versão). Módulo `:meetube`
  vendorizado do MeeTube TV 2.1.6 standard (beta181, re-vendorizado do 2.1.1 com patches locais reaplicados, checagem de update da pagina desligada e downloads offline fora do recorte sem ponte; beta199 tirou e recolocou o 2.1.6 standard limpo a pedido dele, patches minimos: botoes Assistir proximo/Colocar na fila no menu do tile usando a ListQueue do player, e staysPut nao engole Play/Play-Pause com miniplayer aberto para o comeBack voltar a tela cheia); ele não quer anúncio e
  não precisa instalar app separado. Embutir o MeeTube pôs o
  Mosaico inteiro sob GPL-3.0 (LICENSE na raiz), decisão consciente
  dele em 2026-12-20. Backup da beta121 em
  `backup/beta121-redonda`, que só volta se a Alberta disser que não
  dá para ter o L no YouTube. Desde a beta129 todos os canais
  live do YouTube tocam pelo motor do MeeTube sem abrir o
  aplicativo/página dele (decisão dele em 2026-12-20 depois da
  prova da TN na beta128: "vamos colocar todos com o motor do
  meetube") — resolução em Java como visitante
  (VISIONOS/IOS_PRODUCER, sem conta/SABR) + motor nativo
  vendorizado em superfície do Mosaico, sem anúncio e com L, em
  tela cheia, na quadra do mosaico 2/3/4 (teto 720p; expandir
  sobe o teto no mesmo motor), na prévia grande "Continuar
  assistindo" da home (muda, sem foco; Retomar promove o mesmo
  player) e na prévia de Canais (com o áudio do canal
  focado, beta141). Embed que não é do
  YouTube (Dailymotion) e sinal HLS/DASH aprovado seguem no
  player de sempre. O player oficial do YouTube foi arrancado
  na beta135 (Helber em 2026-12-21: "tem que arrancar aquilo
  e colocar outro", "nada de atraso"): falha do motor tenta
  de novo com resolução fresca, nascendo na cabeça da live,
  sem teto de tentativas; a reserva é o sinal HLS/DASH
  aprovado do próprio canal, quando existe. Nunca o oficial
  (controles, propaganda, atraso de 12h) nem tela morta; a
  página só abre nas emergências das betas138/139 abaixo.
  Na rota
  de canal o controle é do Mosaico, igual a qualquer canal
  (beta127, prova dele na beta126): OK abre o menu/display do
  canal, cima abre os canais rápidos e Voltar sai direto para
  Canais/mosaico. O botão YouTube da home continua com a página
  do MeeTube e o controle dela; com o mini player aberto, Voltar
  curto ou Play/Pause volta para a tela do vídeo (como no Cobalt,
  beta128, com selo visível), assistindo filme/vídeo em tela
  cheia o Voltar curto sai do MeeTube para a home (beta130,
  pedido dele: antes só minimizava e o Voltar seguinte voltava
  ao vídeo, loop sem saída pelo Voltar curto), navegando na
  página o Voltar navega nela e Voltar longo sai sempre. O atraso de
  12h+ é do player oficial em tile (não do MeeTube); a beta127
  reforçou a checagem de live edge dele e a beta128 pôs vigia de
  tile travado (heartbeat, retomar na borda e reconectar) para
  quadra congelada nunca ficar morta ao lado da irmã tocando.
- Sem player oficial do YouTube em superfície nenhuma
  (beta135, fotos dele com TN/A24/LN+ nos controles do
  oficial): quadra do mosaico, tela cheia, prévia da home e
  prévia de Canais são motor do MeeTube; falha transitória
  reconecta no motor com espera crescente (teto de 60 s) e
  estado "Reconectando no motor…" na tela; proteção/live
  encerrada cai para o HLS/DASH aprovado ou busca a live
  nova do snapshot em 60 s. Cada (re)sintonia nasce na
  cabeça da live — nada de atraso, nunca 12h atrás. O
  player embutido que sobrou só aceita o embed Dailymotion
  da Panamericana e recusa id do YouTube na construção.
  Beta136 (fotos dele: C5N/TN/A24 pretos com selo MeeTube):
  vigia do primeiro quadro no motor — sem tocar em 12 s,
  refaz alternando formatos numerados ↔ manifesto HLS da
  mesma live, com estado visível na própria superfície
  ("Carregando/Reconectando no motor…"), nunca preto mudo;
  player fechado não ocupa a fila única de resolução.
  Beta137 (fotos dele: home/tela cheia presas em
  "Reconectando no motor…"): resolução rotaciona cliente de
  visitante por tentativa (VISIONOS/IOS_PRODUCER/ANDROID/
  IOS) e só entrega endereço provado com segmento real no
  aparelho; teto de altura desce nas tentativas seguintes
  (720p/480p); motivo da falha visível no estado.
  Beta138 (foto dele na beta137: tela preta com "playability
  LOGIN_REQUIRED · tentativa 5"): a rotação da beta137
  martelava a rota de visitante, trocava o visitorData a
  cada tentativa, descartava o motivo da recusa e mostrava
  só o erro do IOS, que recusa visitante mesmo em rede
  limpa. Disciplina agora é a do streams.ts do próprio
  MeeTube: escada de visitante só VISIONOS → IOS_PRODUCER
  (indisponível/segmento recusado), motivo preservado e
  classificado (anti-robô ≠ idade/membros), anti-robô com
  uma única nova tentativa de visitorData novo e depois
  freio compartilhado entre superfícies e persistido (10 min
  dobrando até 60, uma sondagem ao fim da espera, três
  passagens esquecem), visitorData guardado por uma semana,
  falha recente da mesma live compartilhada, diagnóstico
  agregado e esperas de reconexão mais espaçadas. Com o
  freio ligado nenhuma superfície pergunta ao visitante:
  HLS/DASH aprovado toca já; tela cheia sem essa reserva
  abre a página embutida do MeeTube direto na live como
  emergência (rota com conta/SABR quando ele estiver logado
  nela), com controle do Mosaico e L. A rota normal do
  canal continua sendo o motor sem página. Beta139
  (foto/vídeo dele na beta138: Canais preso no freio de
  8 min, tela cheia na página com a CHV ao
  vivo): a outra metade do streams.ts é a rota da conta/SABR
  primeiro durante o freio, não a espera — prévia única
  (Canais/home) sem HLS aprovado usa a página em modo prévia
  (muda, sem foco, sem interface) na recusa anti-robô/login,
  e falha dela agenda nova tentativa sem loop; quadra do
  mosaico continua sem página, com HLS aprovado ou espera
  honesta e sondagem agendada, e expandir abre a emergência.
  Beta140 (vídeo detalhado dele na beta139: home/
  recomendações do MeeTube vazando em Canais, tela cheia e
  home, OSD/ajuda sobre a live, recarga ao abrir/voltar,
  A24 morta 17–18 min na quadra, dica sobre a legenda e
  selo Áudio sem imagem): página de canal nasce coberta
  ("Carregando…") até player cheio com quadro decodificado
  e a interface da página fica escondida em toda superfície
  de canal (botão YouTube da home segue inteiro); prévia de
  Canais e página da quadra são adotadas pela tela cheia no
  mesmo player/live; mosaico ganha no máximo UMA página de
  emergência na quadra sem HLS durante o freio (áudio da
  focada, expandir adota), as demais esperam com motivo;
  dica do mosaico é pílula acima das legendas e selo Áudio
  só com imagem tocando. Atraso/jump da TVN no vídeo não foi
  dado como corrigido sem prova da posição inicial SABR.
  Beta141 (vídeo dele na beta140, Canais TN↔C5N): prévia de
  Canais do YouTube sem áudio e "Forbidden numeric value:
  NaN" a cada troca de foco, com textos de estado
  sobrepostos/embaralhados. Causa do NaN: live sem
  approxDurationMs virava duração NaN no parse e o
  JSONObject da carga recusava — primeira sintonia morria
  sempre, só a segunda (HLS) entrava. Número da carga é
  sempre finito; prévia de Canais tem o áudio do canal
  focado no motor e na página de emergência (home continua
  muda); um único dono do texto de estado por superfície
  (motor/página), host nunca escreve por cima.
  Beta146 (ele assistindo no MeeTube embutido, segurou o OK numa
  sugestão para salvar em Assistir mais tarde e o vídeo sugerido
  abriu na hora, saindo do que ele assistia): com o player
  ocupado, holdTile() devolvia null e o OK disparava no
  key-down, sem esperar o HOLD. A sugestão focada da WatchPage
  (zona related) é segurável igual ao tile da home — OK curto
  abre no soltar, OK longo abre o menu do tile (Watch later)
  sem trocar o vídeo atual; botões/barra do player e menu já
  aberto seguem com OK imediato.
  Beta148 (vídeo dele na beta147, mosaico de 4 com Gaules e
  TN no YouTube: um rodando, o outro parado no quadro, sem
  erro na tela; ele mandou arrumar em 2, 3 e 4): cada
  motor/página do MeeTube pedia foco de áudio ao Android
  mesmo mudo (handleAudioFocus sempre ligado no
  NativeVideo) e quem perdia o foco era pausado pelo
  sistema — só a última live do YouTube tocava, as irmãs
  congelavam sem erro. Foco de áudio agora é só da
  superfície audível (quadra focada do mosaico 2/3/4,
  prévia de Canais com som, tela cheia/página); quadra
  muda e prévia muda da home não pedem foco, nunca são
  pausadas por ele, e ao largar o foco o motor retoma se
  o sistema tinha pausado. Duas ou mais lives do YouTube
  simultâneas no mosaico 2/3/4 são o comportamento
  esperado; página de emergência continua máx. uma quadra.
  Beta149 (foto dele na beta148: assistiu vídeos no MeeTube
  embutido, voltou ao mosaico 4 e as quadras do YouTube não
  carregavam, só áudio — Gaules preso em "Carregando...",
  TN no freio anti-robô): fechar o MeeTube libera decoder,
  superfície e foco de áudio explicitamente antes do
  release, e retry do motor sem quadro/decoder disputado
  reusa a resolução em cache — só endereço recusado
  (expirado/rede/stream) pede resolução fresca ao
  visitante, nunca martelar até o freio ligar.
  Beta150 (foto dele na beta149, mosaico de 4: Gaules 1
  preso em "Carregando...", C5N no freio já em 19 min — a
  beta149 não bastou): página de emergência da quadra tem
  vigia de cobertura (quadro pronto revela depois de
  graça mesmo sem player "cheio" — painel/chat escondido
  não conta como aberto; sem quadro em 35 s falha honesta
  para espera/reserva, nunca "Carregando..." infinito);
  freio anti-robô fixo de 10 min, sem dobrar/escalar
  (persistido antigo é cortado no teto); resolução fresca
  só para endereço expirado, cache/falha compartilhados
  entre superfícies e pergunta ao visitante com
  espaçamento global; agendamento de nova tentativa por
  quadra deduplicado (só o último vale).
  Beta151 (fotos dele na beta150, mosaico de 4 tudo com
  vídeo mas travando, overlay "Reconectando no motor…"
  sobre C5N/Gaules 1 tocando atrás, alternando entre
  quadras): erro transitório em quadra que já tocava
  renova invisível e na hora — endereços novos no lugar
  (como a página do MeeTube faz), sem overlay, sem espera
  e sem recarregar a live; overlay só quando realmente
  sem quadro. Endereço recusado (403) nunca volta pelo
  cache jovem compartilhado, renovação urgente não dorme
  no espaçamento do visitante nem atrás da falha
  compartilhada, e prévia/quadra revelada não varre
  painéis da página a cada poll. Sintonia fria mantém
  freio fixo de 10 min e ritmo espaçado da beta150.
  Beta152 (foto dele na beta151: legenda de botões grande
  sobre as quadras inferiores, "mais discreta, mais pra
  baixo"): legenda do mosaico pequena (11sp), translúcida,
  encostada na borda inferior, some com fade em poucos
  segundos e, depois de sumir, só volta com entrada do
  controle — relayout sem tecla não a traz de volta.
  Beta153 (pedido dele aproveitando a atualização: nome dos
  canais "em cima no canto e nao embaixo"): nome do canal
  em pílula pequena e translúcida no canto superior
  esquerdo de cada quadra do mosaico, com reserva no canto
  direito para nunca encostar no selo Áudio; fora da prévia
  da home e da tela cheia.
  Beta154 (Helber na beta153: MeeTube preto nos quadrantes,
  só áudio na tela cheia): a cortina preta do motor nunca
  cobre superfície do host — nasce fora no modo host,
  place() sem layout já a resolve e tocar/tamanho de vídeo
  revelam a imagem na hora, sem depender de novo layout.
  Legenda discreta (beta152) e nome no canto (beta153)
  intactos, sem interceptar toque/foco.
  Beta155 (vídeo dele na beta154: Gaules 1 preto no
  quadrante com selo Áudio, OK tela cheia toda preta por
  segundos, volta ao mosaico presa em "Carregando..." até
  a thumbnail): canal na página de emergência tem a
  imagem cheia na superfície do canal — caixa/show que a
  página escondida reporta não encolhe nem cobre o
  quadro; cobertura da página e vigia do motor só
  confiam em quadro renderizado de verdade (áudio
  tocando/tamanho de vídeo com preto não é sucesso);
  expandir/voltar com quadro na tela renova invisível no
  lugar, sem recarregar a live nem apagar a imagem.
  Beta149–154 intactas (decoder/foco, freio fixo,
  renovação invisível, legenda discreta, nome no canto,
  cortina fora do host).
  Beta156 (Helber na beta155: "continua igual" — Gaules 1
  preto, tela cheia apaga, volta Carregando; CNN Brasil
  tocando, rota idêntica no catálogo, nenhum dos dois tem
  HLS aprovado): investigação do zero achou três furos
  com evidência — (1) na página de emergência a WebView
  continuava opaca por cima da superfície e o cut() do
  native.js dependia da caixa da seção escondida para
  abrir o buraco (beta155 só tirou a cortina do Java);
  canal/prévia agora é página transparente inteira
  (fundo/clip/visibility), host manda na tela; (2) teto
  de 720p só existia na rota numerada — na rota HLS o
  Picker pegava a variante topo sem teto, e a quadra
  nascia 1080p60/VP9 ao lado das irmãs; teto de altura
  e fps (720p30 na quadra, codec antes de fps) vale nas
  duas rotas e na página; (3) renovação no lugar zerava
  o frameTold e o vigia cobrava quadro novo que nunca
  redispara, forçando recarga em loop — vigia cobra
  carga nova (awaitingFrame), não renovação. Estado
  honesto com diagnóstico na quadra: rota/formato no
  motor, página/sem quadro há Xs na emergência.
  Beta157 (vídeo dele na beta156: A24 em tela cheia toca
  Full HD, volta ao mosaico e a quadra fica "quadro
  pronto, revelando" por 10 s+ antes de aparecer): a
  graça de 10 s da beta150 virou espera obrigatória —
  com o quadro pronto o poll para de ler player cheio
  (coverSettled), a condição nunca fechava e a
  cobertura só saía no fim da graça. Quadro renderizado
  revela a quadra na hora, sem player cheio e sem
  graça; sem quadro, cobertura e prazo de falha honesta
  seguem como estavam.
  Beta158 (Helber na beta157: Voltar dentro do MeeTube
  caía na home do Mosaico; TN sem áudio no mosaico):
  Voltar no botão YouTube navega no histórico da página
  (filme, mini, busca) e só sai na raiz, quando a página
  pede — substitui a saída direta da beta130, cujo sinal
  "assistindo" o poll lia errado navegando desde a
  beta150 (painel só visível); Voltar longo sai sempre e
  Play/Pause no mini volta ao vídeo. Volume do host é
  estado guardado, não evento: volumeHost antes de o
  player nascer vale na carga e na renovação, e a quadra
  focada (motor ou página de emergência) desmuta com
  volume 1 — irmãs seguem mudas.
  Beta202 (diagnostico: motor visitante anonimo cai no
  LOGIN_REQUIRED com freio de 10 min e a pagina de emergencia
  toca pela conta -- TVHTML5+Onesie+signatureTimestamp+n+SABR
  no askSigned/sabrStreams do app.js -- mas pagina por quadra
  nao escala no Stick de 2 GB): ponte SABR autenticada UNICA
  sem 4 WebViews. Uma pagina oculta 1x1 invisivel, muda, sem
  foco/tecla/poll (MeeTubeSabrBridge singleton, fila serial
  das quadras, mesmo video compartilha resposta, prazo 30 s,
  recusa definitiva cala 2 min) expoe
  window.meetubeSabrResolve no app.js reaproveitando
  sabrStreams/askSigned e devolve JSON serializavel
  {videos,audios,live,sabr} ou {status,reason}; as 4 quadras
  tocam no NativeVideo (beginHost SABR teto da superficie,
  quadra 720p30, volume so da audivel), renovacao de sessao
  vencida pede sessao nova a ponte (fresh=forgetStreams, como
  renewInPlace) e renova no lugar (NativeVideo.renewHost com
  SabrLive.renew nos mesmos itags). Ponte que falha/demora/
  sem login cai no fail exato de antes: pagina de emergencia
  (beta201) ou HLS aprovado, fila/miniplayer do MeeTube 2.1.6
  intactos. Nao repetir betas186-193 (Java TVHTML5 Bearer URL
  direta) nem WebView oculta por sintonia roubando foco.
  Bug cache beta200/201 corrigido de verdade: a condicao OU
  devolvia endereco recusado 403 <60 s pelo termo "sem pedido
  fresco" mesmo com addressesRefused; agora recusado nunca
  volta (cachedResolutionReturned provado em teste) e sai do
  cache compartilhado. LPM TV (Suriname): site oficial
  lpmnews.com em construcao, sem HLS/YouTube oficial achado --
  nao entra restream pirata; so com sinal oficial verificado.
  Beta203 (Helber: "De Cuba, nada?"): Cubavision
  Internacional entra no Mundo 2 em trial pelo HLS oficial
  da teveo.cu (plataforma do ICRT/Televisión Cubana),
  provado fora de Cuba em 2026-12-28 (manifesto 200,
  variantes 720p/480p/240p h264+aac, segmento 206). E o
  unico canal cubano liberado para o exterior: Cubavision,
  Canal Caribe, Tele Rebelde e Multivision responderam 403
  no mesmo teste (geo, so dentro de Cuba) e nao entram;
  restream pirata nunca. Catalogo no IPTV-Stream-Lab
  (channels.json + remote-catalog.json, 173 canais);
  prova no Brasil e o Stick dele (trial).
  Beta201 (Helber na beta200: anti-robo continua, uma quadra
  esperando): causa e arquitetura -- teto de 1 pagina de
  emergencia (beta140) garantia espera com 2+ quadras sem HLS
  no freio; TN/T13 sem fallback no catalogo. Agora ate 4
  paginas (estado/audio/foco por quadra, beta148), previa com
  teto 720p30 tambem no decodes() SABR, HLS oficial TN
  (vodgc/Clarin) e T13 (dps.live/rudo) como reserva provada
  manifest+segmento, cache jovem recusado nunca volta.
  Beta198 (Helber na beta197: uma quadra sempre no
  anti-robo, "tem que rodar tudo, estava tudo funcionando
  perfeitamente" -- beta150 carregou tudo com o cache
  quente): cache de enderecos resolvidos persistido por
  90 min entre aberturas/atualizacoes (antes so memoria:
  reabrir reperguntava todas as quadras ao visitante e
  acordava o freio) e renovacao urgente nao fura mais o
  espacamento de 5 s do visitante (furo da beta151).
  Beta164 (Helber na beta163: mosaico de 4, quadra do
  MeeTube expandida para tela cheia, tela preta em ~5 min):
  keepScreenOn era marcado só na superfície nativa do tile,
  INVISIBLE nas rotas do motor/página — view invisível não
  segura a tela acordada; ao expandir as irmãs são liberadas
  e nenhuma view visível segurava, então o Fire Stick
  entrava no Ambient Mode/preto. A view visível do motor e
  a da página embutida marcam setKeepScreenOn(true) na
  construção, como o player nativo e o embed já faziam.
- Lista "Mundo 2" (2026-12-21, pedido dele ao ver os 113
  canais da expansão misturados): canal marcado
  `collection: "mundo-2"` no catálogo vive só na lista
  Mundo 2 de Canais — fora das listas por país, de
  Internacionais, da lista rápida e do ciclo das setas
  laterais dos outros canais (e vice-versa). Só mistura
  nos Favoritos, quando ele favoritar. Canais reabre na
  lista Mundo 2 com um deles tocando. Recentes/Continuar
  assistindo são o histórico dele e continuam como sempre.
- Gaules são três canais (YouTube "Gaules", "Gaules 1" e Gaules · Kick)
  e as setas circulam pelos três. Canal em trial só sai do trial com o
  veredito dele na TV; silêncio não é confirmação nem recusa.
- TV Aberta trial (2026-12-24, "Pode colocar tudo"; beta169/170 em
  2026-12-25, ele: "quero que você pegue as transmissões e coloque
  no mosaico", "pode pegar players o que for preciso, procure
  todos lugares. Busque exaustivo oficial"): lista separada em
  Canais, na ordem Globo, Band, SBT, Record, RedeTV!, TV Gazeta,
  TV Cultura e TV Brasil — fora de Internacionais e das listas por
  país, sem misturar; só Favoritos mistura, se ele favoritar.
  Transmissão dentro da quadra do mosaico 2/3/4, nunca só página/
  vitrine, restream pirata nunca: live oficial verificada no
  YouTube da emissora (SBT, Band Jornalismo, RedeTV!, TV Gazeta,
  TV Brasil) ou HLS oficial aprovado (TV Cultura) primeiro; sem
  live direta, o player oficial da própria emissora toca na
  quadra, um por quadra, player extraído preenchendo o
  quadrante E a tela cheia sem site/vitrine em volta (beta170,
  ele: "Ainda tem muitos que abrem no site e não quero o site,
  quero os canais" + "Player preencher quadrante e tela cheia
  também, sem site" — TvAbertaPlayerScript promove o
  <video>/<iframe> do player, clica play e reaplica via
  MutationObserver; sem player achado, login da emissora
  continua visível) (Globo e Record só assim: login/DRM, sem
  HLS/YouTube linear oficial público — nunca contornar). Vem do
  catálogo com `collection: "tv-aberta"` e `official_page_url` só
  da allowlist fechada de hosts em `TvAbertaChannels` — catálogo
  sem isso mostra só o que tiver, canal inventado nunca. Prévia de
  Canais/home segue logo + status sem WebView carregando;
  abrir/Retomar/favorito/lista rápida/setas sintonizam na quadra
  preservando a composição, expandir mantém o mesmo player,
  Voltar ao mosaico não fecha nem recarrega, e `saveTiles` grava a
  emissora em `mosaicTiles` como qualquer canal. WebView
  endurecida: navegação só HTTPS (intent:/file:/data:/http
  bloqueados), sem arquivo/conteúdo local, sem bridge JavaScript,
  permissão/seletor de arquivo negados, SSL/processo morto com
  falha honesta. Fonte/status consistentes ("TV Aberta", "Player
  oficial da emissora") em lista rápida, favoritos e linhas de
  Canais; `streamInfo` honesto, sem prometer resolução/codec do
  player. Trial só sai do trial com o veredito dele na TV.

## Argos dentro do Mosaico ("Argos cérebro, Mosaico tela")

- O Argos decide fila, elegibilidade, anti-repetição e narração; o
  Mosaico desenha. Nunca redesenhar nem alterar a tarja pronta: ela
  entra inteira e inalterada do núcleo fixado, com o logo oficial
  animado do Argos. Só a lateral do L é construída aqui, sem repetir
  nada da tarja de baixo.
- Alarme de chuva da Liberdade no L (beta147): pin do core no
  merge do PR #947 do Monitor-Global (Argos TV 1.0.244,
  `30994095eecd40241d3a26fab340126c15923b2f`) e host lendo os fatos
  `rainAlarm*` do Bundle (protocolo com os tetos do remetente,
  adapter tudo-ou-nada: escore/quadro inválido = ausência
  inteira) até `ArgosTarja.RainData.withAlarm` no bridge — o
  core reconstrói via `RainForecast.Summary.alarmFacts` e
  desenha a tarja central premium do alarme (distância/direção,
  intensidade·área, chegada) igual ao overlay, sem redesenho
  no host. Categoria continua `rain`; fila serial, tempo,
  lateral com mapa/pin da Liberdade e controle livre intactos.
  Argos antigo sem os campos = chuva por previsão de sempre.
- Pin do core na beta159: merge do PR #954 do Monitor-Global
  (Argos TV 1.0.250, `946f38828dcd0599e1018bc45e61dfe131d1f750`),
  trazendo ao L a previsão premium (1.0.245), o painel Argos TV
  no celular (1.0.246), cell broadcast uma vez só (1.0.247),
  criticidade CGE (1.0.248), INMET com teto de validade de 6h
  (1.0.249) e a diagramação da tarja de previsão (1.0.250).
  Host sem adaptação: só pin e bump, compatibilidade provada
  pela validação no head exato do PR.
- Lateral preta no começo do alerta nunca mais (beta166, foto
  2026-12-24 19:17, CGE alagamentos SP no mosaico 4: "MAPA
  METEOROLÓGICO / Aguardando frame do radar…" e depois o mapa;
  ele: em quase todos os alertas sempre começa tela preta). Duas
  causas: o bridge criava a tarja CGE sem placeholder/expectFrame
  (mapSpace 0, placeholder preto do host) e o Argos gerava o
  frame só na detecção, sem cache entre eventos. Agora CGE com
  frameExpected/meta reserva o inset no core como chuva/
  temperatura (frame tardio por setMapFrame, sem fallback
  dobrado), o placeholder do host é premium animado (vidro
  azul-noite, radar dourado vivo, pin pulsando, escopo real,
  barra de consulta — nunca preto vazio nem texto pelado) e o
  Argos TV mantém cache last-good por escopo + pré-carga
  periódica fora do alerta, com a meta honesta do frame.
- Com mapa, a coluna é só validade acima do mapa maior até a borda
  vermelha, e os detalhes vão no rodapé rolante existente — uma tarja
  só, a de sempre, sem mudar o corpo dela. Sem mapa, lateral cheia com
  os detalhes. Fundo limpo: nada atrás das letras competindo com a
  leitura.
- Título do sismo com a cidade real no L (beta167, pin no merge
  do PR #971 do Monitor-Global, Argos TV 1.0.257): tarja e lateral
  dizem "perto de <cidade mais próxima>" do contexto USGS/GeoNames
  real, em vez da região genérica da fonte ("SAO PAULO, Brasil"
  perto de Presidente Bernardes/Presidente Prudente, foto
  2026-12-24); sem contexto real, título da fonte.
- Fila única serial: tudo entra em L, um aviso espera o outro acabar,
  tempo cheio contado da exibição confirmada, nada atropela, fura, se
  perde ou é recusado. O L é automático, sempre ligado (sem toggle)
  e incorporado sem contato com o controle: nenhuma tecla é
  consumida por causa do aviso — OK/Voltar/setas comandam a tela de
  baixo (vídeo, MeeTube, mosaico, home, Canais) e o painel continua
  acima até o tempo inteiro acabar, sem dispensar antes da hora.
  Menu do canal, home e Canais cabem ao lado da coluna/tarja. O
  volume não abaixa.
- Cell broadcast/CAP severo e extremo sempre na tela, sem falhas: som
  imediato e fallback em overlay sem confirmação do L em ~1,5 s, mesmo
  com o botão do celular desligado.
- Tempos firmados não se mexem sem ele pedir (Defesa Civil no máximo
  ~17 s; cell broadcast 20 s; em L o tempo é o mesmo do overlay).

## Publicação

- Autorização permanente dele: merge e publicação por conta própria com
  CI verde, avisando o resultado; nunca publicar com CI vermelho e
  nunca pedir autorização de novo para o que já está autorizado.
- Fluxo: validar no head exato do PR → merge → `assinar-apk.yml` →
  `publish-mosaico-release.yml` com run assinado, tag e asset exatos →
  conferir o SHA-256 da release → atualizar o `latest.json` em
  `cena-downloads` (branch `mosaico-tv`) → reler o manifesto do canal
  que o Fire Stick lê. Só anunciar depois dessa conferência.
- Mudança no núcleo: merge no `Monitor-Global` primeiro, depois trocar
  o `argos-core.pin` para o SHA do merge e revalidar aqui.
- A integração do GitHub não escreve nem dispara workflows: isso é pelo
  navegador logado. Assets binários entram como fonte em texto e
  decodificam no build (ex.: bandeiras `.b64`); tarefa de saída gerada
  no Gradle precisa de dependência explícita, senão a assinatura quebra
  com a validação verde.
- Cards de cotações da lateral diagramados na mesma grade: card
  único preenche a coluna (nada flutuando no meio), valor no mesmo
  tamanho/linha com ou sem gráfico; card fechado/sem série não
  desalinha do card vivo ao lado.
- Beta209 (video do Helber 2026-12-29: mosaico 4 CNN/SIC/TN/CHV
  com a imagem do CHV em tela cheia translucida sobre as quadras,
  "toda vez que eu trocava de canal aparecia essa tela"): a
  superficie do MeeTube guardava largura/altura/margens explicitas
  da sintonia anterior e, sem layout novo, ficava em tela cheia
  dentro da quadra pequena -- superficie e camada separada atras
  da janela, clip de ancestral nao contem. Correcao na classe:
  carga nova (motor ou pagina) zera a geometria e reposiciona pela
  caixa real, place() trava o retangulo dentro do pai
  (clampSurfaceRect), largura zero volta a MATCH_PARENT, anexar
  recalcula, fechar esconde a superficie antes de remover; toda
  sintonia nova libera a quadra INTEIRA antes de nascer (motor,
  pagina de emergencia, player oficial, embed e nativo -- nunca
  dois players vivos na mesma quadra apos troca, reuso libera os
  outros tipos), previa de Canais nao adotada fecha na hora; a
  grade mede/posiciona so quadras exibidas ou a tela cheia vigente
  e zera/esconde qualquer outro filho, ordem de composicao e o
  indice da quadra; restauracao do mosaico forca layout novo das
  superficies; a pagina oculta da ponte SABR tem a superficie
  suprimida de verdade (so resolve, nunca desenha). Ponte SABR
  beta202, MeeTube 2.1.6 beta199 (fila/miniplayer), HLS TN/T13
  beta201, Cuba beta203 e Alberta na TV beta208 intactos.
- Beta206 TESTE Alberta na TV (2026-12-28, ordem dele): ela inteira na lateral do L acima dos detalhes/mapa sem tampar, boca com voz Camila rotulada TESTE, piscada/capa/flutuacao, chave `argos_alberta_teste` ligada no teste e codigo isolado removivel (AlbertaTvTest/Draw + hook no painel). Depois do veredito dele na TV, tira o teste e aplica oficial ou remove.
- Beta210 (filme do Helber 2026-12-29 11:38, previsao no L
  "Continua hein": faixa branca degrade atras do titulo, hora a
  hora repetida central/lateral/ticker, lateral espremida
  ilegiveis sob a Alberta): tres causas provadas -- o bridge
  nunca ligava forecastSideColumn (fato explicito do host que
  a 1.0.264 criou), entao o core desenhava as celulas na
  central com a lateral aberta; o divisor de celula do core
  usava drawRect com largura/altura no lugar de direita/baixo
  e empilhava retangulos translucidos sobre o titulo (corrigido
  no core 1.0.268, pin atualizado); e a lateral desenhava 8
  linhas na area que sobrava sob a Alberta com piso de fonte
  maior que a linha. Correcao: bridge liga o fato no L
  efetivo da rota FORECAST, ticker do core complementa sem
  repetir, Alberta inteira menor na previsao garantindo
  >=205u de detalhes e lateral paginada com linhas >=27u
  (5 por pagina na area garantida, 8 na folgada). Beta209,
  SABR, MeeTube 2.1.6, HLS, Cuba e Alberta v2 intactos.
- Beta211 (defeito "Nuvio na frente, ouve alerta, nenhuma
  tarja"): o host do Argos julgava "assistindo" so pelo estado
  interno (fullscreen/mosaico/MeeTube/fila hospedada), sem ciclo
  de vida -- registrado de onCreate a onDestroy, em background
  com outro app na frente o heartbeat respondia 1, o SHOW era
  aceito, o L era desenhado invisivel e o watchdog de 1,5 s do
  startOnce mandava ACK_SHOWING sem frame; o Argos narrava pelo
  ack e nao desenhava o overlay sobre o app aberto. Correcao:
  flag de primeiro plano do host ligada em onStart e desligada
  em onStop (antes do dreno REASON_HIDDEN, que continua valendo
  para o que exibia/enfileirava), dentro de argosWatching via
  ArgosWatchingGate (decisao pura testada): sem foreground,
  watching=false mesmo fullscreen/fila/MeeTube, heartbeat 0,
  SHOW volta ACK_DONE not_watching e o Argos cobre pelo overlay
  sobre o app aberto; o mesmo gate no display/startOnce
  (post/OnPreDraw/watchdog): fora de primeiro plano nunca
  ACK_SHOWING, atual + enfileirados encerram hidden para
  reenfileirar/cobrir, watchdog preservado em primeiro plano
  (tarja preta). Em primeiro plano assistindo nada muda: fila
  hospedada sobre home/Canais continua, L sem contato com o
  controle. Beta210/previsao, beta209, MeeTube 2.1.6 limpo
  (fila/miniplayer), ponte SABR, HLS oficial, Cuba e Alberta v2
  intactos.
- Beta218/beta20 mobile (Helber 2026-12-31: CNN Brasil
  terminava o jornal e parava, nao continuava para o proximo):
  causa provada -- o motivo "live encerrada" so nascia ao
  resolver uma live ja morta; tocando, o fim nunca chegava ao
  host (relatorio do Numbered com stands/fim era descartado no
  modo host, ninguem chamava over() sem pagina, erro generico
  renovava no cache de 90 min da live morta para sempre).
  NativeVideo avisa onHostEnded (uma vez por carga) e
  onHostStands; stands confirma resolvendo fresco furando o
  cache (1x/min no maximo), ponte SABR over=true e fim HLS
  viram "live encerrada", cache da live morta sai do
  compartilhado. TV: jornal terminou forca releitura do
  snapshot e so sintoniza outro video_id (reconfere 30 s, sem
  reperguntar visitante nem esperar freio); celular ja fazia
  isso desde a beta18. Troca leva no maximo um ciclo do
  coletor (~5 min) mais a reconferencia -- instantaneo nao e
  prometivel com snapshot como fonte.

## Troca MeeTube -> Cobalt (beta220 TV / beta22 Mobile, 2027-01-01)

Ordem do Helber ("Troca tudo", confirmada "Aprovo seguir e trocar tudo pelo
Cobalt"): o módulo `:meetube`, toda classe `MeeTube*` e a ponte SABR saíram.
O botão YouTube da home (TV e celular) e a emergência anti-robô/login em tela
cheia abrem o TizenTube Cobalt v2.0.2 embutido no módulo `:cobalt` (binário
oficial da release reisxd/TizenTubeCobalt pinado por SHA-256 por ABI, baixado
e conferido no build; TV armeabi-v7a sem biblioteca arm64 no APK, celular
arm64-v8a), sem APK separado, sem segundo ícone e sem debuggable. Quadra do
mosaico 2/3/4, prévia e tela cheia de canal tocam o HLS da mesma live no
Media3 do host (teto 720p30 na quadra), resolvido pelo resolvedor visitante
Java do host (cache, freio de 10 min, cabeça da live); o Cobalt não desenha
em quadra nem prévia. O L do Argos entra sobre a activity do Cobalt pela
`CobaltLBridge`, na mesma fila serial e no mesmo tempo do host. As regras
históricas do MeeTube acima valem como histórico até a beta219/beta21
(baseline intacta na main 08799a9); onde elas descrevem página/motor/SABR do
MeeTube, esta seção é a vigente. Prova no aparelho (Fire Stick e celular)
continua sendo o veredito: sem ela, nada de anunciar como provado.
Beta223 TV/beta24 Mobile (Helber 2027-01-01: "no cobalt o L entra, mas a
tela nao encolhe, entao a imagem fica cortada. No mosaico o L funciona
normalmente"): a `CobaltLBridge` não só reparenta o painel do L para a
janela do Cobalt — ela recolhe o conteúdo da janela dele
(`android.R.id.content`, onde a superfície do Chromium mora) para o
retângulo topo-esquerdo com a mesma geometria da grade do host
(`ArgosEventPanel.videoScale`, grau em passos de 1/4, medida par),
enquanto o L está visível, e restaura o tamanho original exato quando o
L sai, o painel é removido ou o Cobalt sai de primeiro plano. É resize
de layout, nunca scale/translation sobre o quadro pronto (cortaria ou
distorceria), sem reparentar/remover/desfocar view do Cobalt: fila,
miniplayer, Voltar e foco seguem nativos, nenhuma tecla é consumida,
tarja pronta inteira e fila serial/tempos do host intactos. TV e
celular avisam o grau no mesmo `applyArgosFraction` que recolhe a grade
deles (celular via `TvYouTubeBridge.applyCobaltDegree`); regressão em
`CobaltLSqueezeTest` + contrato em `CobaltTrocaTest`. Prova no Stick e
no celular (imagem inteira recolhida, fila/miniplayer/Voltar/foco)
continua sendo o veredito.

Beta224 TV/beta25 Mobile (fotos do Helber 2027-01-01 17h18, quatro
frentes): (1) L em pé no celular empilha as quadras visíveis numa
coluna só, cada uma 16:9 exata na largura recolhida de 70%, grade
centrada na zona acima da tarja — a grade recolhia só na largura e
herdava a altura inteira da tela (altura -1), virando quadra enorme
preta com vídeo em faixa; Canais continua escondido com o L na tela
e a tarja nunca cai sobre ele, grade normal restaurada ao fim do
aviso. (2) CNN Brasil na quadra em espera anti-robô: sem rota nova
provada para tocar na quadra sem o visitante (sem HLS oficial fora
do YouTube; rodar cliente foi o que ligou o freio na beta137), a
mitigação honesta é a quadra tocável — toque no celular e OK na TV
abrem a emergência Cobalt direto na live em tela cheia, com o texto
da quadra dizendo isso, freio de 10 min e sondagem única intactos.
(3) Segurar Voltar no Cobalt fecha a activity e volta ao Mosaico
(aviso na entrada), porque na raiz a interface do YouTube não fecha
e ele ficou preso nela; Voltar curto, fila e miniplayer nativos
intactos. (4) Atualização publicada aparece sozinha na home da TV
(checagem automática a cada 15 min e ao voltar para a home, aviso
uma vez por versão, nunca por cima do L/YouTube/Canais/abertura,
baixar continua escolha dele; fechar o diálogo de progresso não
engole mais o resultado) — a beta223 com latest.json code265
conferido não apareceu porque a verificação só existia no botão
Atualizar. No celular, Atualizar compara número da beta e busca a
página cheia de releases (per_page=100; com 15 as releases da TV
empurravam a do celular para fora). Regressões em AppUpdateTest,
CobaltExitLogicTest, MobileArgosTest, MobileYouTubeLogicTest e
MobileUpdateLogicTest. Prova no Stick e no celular continua sendo
o veredito.


## beta228 / mobile beta29 — CNN Portugal, botão Cobalt e L da tarja (2027-01-01)

- Foto beta227: CNN Portugal "Canal indisponível" com vídeo atrás. Debug do retry IOL: token Base64 sem URL-encode (`+` vira espaço -> 403 intermitente), falha de token caía no wrapper com `wmsAuthSign` expirado, erro fora da lista de retry e teto de 4 tentativas viravam terminal com último quadro atrás do overlay. Correção: `IolLive` valida HTTP/formato, codifica o token, roda hosts video-auth7/1/6/2 e lança erro; `LivePlayback` tenta de novo com token fresco (sem wrapper expirado, sem terminal para IOL, qualquer código de erro) e limpa o status no primeiro quadro renderizado.
- Botão `‹ Mosaico` do Cobalt é do celular: na TV não é criado (e é removido se existir); no celular continua. Detecção por UiMode televisão/leanback.
- Foto 23:00: tarja de temperatura + mini mapa por cima das quadras, sem L. `displayArgosEvent` aplicava o squeeze antes de `setEvent` e `applyArgosFraction` desistia se a tela ainda não tinha medida. Correção TV+mobile: `setEvent` antes do squeeze e reaplicação via `post` após a medida, para a grade recolher e a tarja ficar no L.
- Versões: TV 2.2.0-beta228 (270), mobile 1.0.0-beta29 (29).


## beta230 / mobile beta31 — cinco canais de notícias do Irã (2027-01-02)

Pedido do Helber: 5 canais do Irã de notícias nos Mosaicos. Lista por país
"Irã" em Canais (TV e celular), separada do Mundo 2 e da TV Aberta, só
sinal oficial (`IranChannels`): Press TV (inglês), HispanTV (espanhol) e
Iran International (persa) com manifesto/variante/segmento provados ao
vivo; IRINN e IRINN 2 (persa, Telewebion/IRIB) em trial — playlist
oficial viva, segmento 403 da máquina de auditoria, prova de geo é o
aparelho no Brasil. Fora: Al-Alam (endpoint oficial 502) e Press TV
French (variante 404). `CountryChannels` inclui IR mas filtra a lista
mundial iptv-org por nome (só os cinco), nunca o país inteiro
(religiosos/restreams fora). Regressão em `IranChannelsTest`.

## beta234 - L no mosaico e icone miniplayer
- Foto beta233: tarja por cima do mosaico sem L; Tizen L ok, icone miniplayer nao aparecia.
- Causa mosaico: applyArgosSurfaceInsets calculava gridSqueeze so com squeeze(), enquanto o Tizen/Cobalt usava max(squeeze,reveal); com reveal>0 e squeeze=0 a grade ficava cheia sob a tarja. Agora a grade usa max(squeeze,reveal) igual ao Cobalt, e MainActivity.onResume reaplica o L ao voltar do Tizen.
- Miniplayer: script so ancorava no botao Like e so era injetado nos primeiros 7s; agora CobaltYouTubeActivity reinjeta a cada 3s enquanto resumida e o script tem botao fixo de reserva Miniplayer quando o Like nao existe.

## beta235 - L forcado com evento ativo, sem caixa miniplayer
- beta234: caixa MINI PLAYER inutil removida; icone fica ao lado do gostei (findLike pt-BR) sem gate de rota.
- L TV nao entrava: squeeze dependia da animacao/visibilidade do painel; agora com argosEvent ativo applyArgosFraction e applyArgosSurfaceInsets forcam 1f em todas as superficies (mosaico, home, fullscreen, youtube) e onResume reaplica a cada 700ms enquanto o evento estiver ativo.
