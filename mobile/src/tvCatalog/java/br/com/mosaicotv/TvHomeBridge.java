package br.com.mosaicotv;

import android.content.Context;
import android.view.View;

import java.util.List;

/**
 * Ponte das peças vivas da home da TV para o celular (beta11):
 * o selo AO VIVO pulsante, o botão Retomar ao vivo de pérola com
 * brilho viajando e a entrada em cascata são exatamente os
 * componentes da TV (PremiumLive, compilado do mesmo arquivo-fonte,
 * sem cópia que diverge). Só a fachada é nova, porque as peças da
 * TV são internas do pacote dela.
 *
 * Os loops rodam só com a peça anexada e visível e param fora da
 * tela; movimento reduzido congela cada peça na pose completa,
 * como na TV.
 */
public final class TvHomeBridge {

    private TvHomeBridge() {}

    /** Selo AO VIVO vivo da TV, tamanho de card da home. */
    public static View liveBadge(Context context) {
        return new PremiumLive.LiveBadge(context, 9.5f, 8, 2.5f);
    }

    /** Botão Retomar ao vivo da TV (pérola, play respirando). */
    public static View resumeButton(Context context, String title,
                                    Runnable activate) {
        PremiumLive.ResumeButton button =
                new PremiumLive.ResumeButton(context, title);
        button.setOnClickListener(view -> activate.run());
        return button;
    }

    /**
     * Ícone vivo da coluna de listas de Canais (beta12), o mesmo
     * PremiumIcons da TV: coração nos Favoritos, play no Gaules,
     * canais na TV Aberta, globo no Mundo 2/países e listas nas
     * demais. A lista selecionada fica acesa, como na TV.
     */
    public static View listIcon(Context context, String list,
                                boolean selected) {
        PremiumIcons.Kind kind;
        if ("Favoritos".equals(list)) {
            kind = PremiumIcons.Kind.HEART;
        } else if ("Gaules".equals(list)) {
            kind = PremiumIcons.Kind.PLAY;
        } else if ("TV Aberta".equals(list)) {
            kind = PremiumIcons.Kind.CHANNELS;
        } else if ("Minhas Listas".equals(list)) {
            kind = PremiumIcons.Kind.LISTS;
        } else {
            kind = PremiumIcons.Kind.GLOBE;
        }
        PremiumIcons.Animated icon =
                new PremiumIcons.Animated(context, kind);
        icon.setLooping(false);
        icon.setHighlighted(selected);
        icon.setActive("Favoritos".equals(list));
        return icon;
    }

    /** Entrada em cascata da home da TV (sobe e aparece em fila). */
    public static void cascade(List<View> pieces) {
        PremiumLive.cascade(pieces);
    }
}
