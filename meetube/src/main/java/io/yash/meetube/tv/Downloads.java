package io.yash.meetube.tv;

import java.io.File;

// Downloads offline do MeeTube TV 2.1.6 fora do recorte embutido no
// Mosaico (beta181): o upstream guarda videos com um servico proprio,
// notificacao e storage do app standalone. Sem a ponte
// download/downloads/removeDownload no Shell, a pagina esconde a
// opcao (hasDownloads() falso) — nunca botao morto. Este stub so
// sustenta as referencias do nucleo (NativeVideo/Ranged) ao esquema
// de arquivo baixado, que no embutido nunca e produzido.
final class Downloads {
    static final String SCHEME = "meetube-file:";

    interface Page {
        void downloads(String list);
    }

    static File file(String address) {
        return null;
    }

    private Downloads() {}
}
