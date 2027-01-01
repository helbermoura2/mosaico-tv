package br.com.mosaicotv;

/**
 * Aplicação do Mosaico sobre a do Cobalt embutido
 * (beta220): o attachBaseContext e a ponte Starboard do
 * Cobalt precisam existir em todos os processos do
 * aplicativo, inclusive os processos filhos isolados do
 * Chromium, que carregam o mesmo classpath do host. O host
 * não tinha classe de aplicação própria, então esta só
 * herda a do Cobalt, sem comportamento novo.
 */
public final class MosaicoApplication
        extends dev.cobalt.app.CobaltApplication {
}
