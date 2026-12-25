package br.com.mosaicotv;

/** Extrai o player oficial da página da emissora (beta170,
 * Helber 2026-12-25: "Ainda tem muitos que abrem no site e
 * não quero o site, quero os canais. Se for preciso pegar os
 * players e colocar dentro do mosaico, coloque" + "Player
 * preencher quadrante e tela cheia também, sem site").
 *
 * Roda dentro da página oficial já aberta na quadra/tela
 * cheia: acha o <video> ou o <iframe> do player (maior área,
 * com dica de player/live no src/classe/título), promove esse
 * elemento para preencher 100% da WebView (quadrante ou tela
 * cheia, o que a WebView estiver ocupando), esconde todo o
 * resto da página, tenta tocar (play + clique no botão de
 * play/assistir ao vivo) e reaplica sozinho via
 * MutationObserver/intervalo quando o player nasce depois
 * (SPA, anúncio, login). Login/DRM continuam da emissora:
 * sem vídeo/player achado, a página fica como está para o
 * login dela — nunca contornado. */
final class TvAbertaPlayerScript {
    private TvAbertaPlayerScript() {
    }

    static String script(boolean audible) {
        return "(function(){"
                + "if(window.__mosaicoTvAberta){window.__mosaicoTvAberta("
                + audible + ");return;}"
                + "var audible=" + audible + ";"
                + "function hint(e){var s=((e.getAttribute&&"
                + "(e.getAttribute('src')||''))+' '+(e.className||'')+' '"
                + "+(e.id||'')+' '+((e.getAttribute&&"
                + "(e.getAttribute('title')||''))||'')).toLowerCase();"
                + "return /(player|video|live|aovivo|ao-vivo|stream|"
                + "globoplay|bandplay|recordplus|mais-sbt|clappr|jwplayer|"
                + "videojs|vjs|bitmovin|theoplayer|dailymotion|youtube)/"
                + ".test(s)?1:0;}"
                + "function area(e){var r=e.getBoundingClientRect();"
                + "return Math.max(0,r.width)*Math.max(0,r.height);}"
                + "function pick(){var best=null,score=-1;"
                + "document.querySelectorAll('video,iframe').forEach("
                + "function(e){var a=area(e);if(a<4000&&!hint(e))return;"
                + "var s=a*(e.tagName==='VIDEO'?4:1)*(hint(e)?3:1)"
                + "+(e.tagName==='VIDEO'&&e.readyState>=2?1e9:0);"
                + "if(s>score){score=s;best=e;}});return best;}"
                + "function promote(e){if(!e)return false;"
                + "document.documentElement.style.cssText="
                + "'background:#000!important;overflow:hidden!important';"
                + "if(document.body)document.body.style.cssText="
                + "'background:#000!important;overflow:hidden!important;"
                + "margin:0!important;padding:0!important';"
                + "e.style.cssText='position:fixed!important;inset:0!important;"
                + "width:100vw!important;height:100vh!important;"
                + "max-width:none!important;max-height:none!important;"
                + "margin:0!important;padding:0!important;border:0!important;"
                + "object-fit:contain!important;background:#000!important;"
                + "z-index:2147483647!important;display:block!important';"
                + "if(e.tagName==='IFRAME'){e.setAttribute('allow',"
                + "'autoplay;fullscreen;encrypted-media;picture-in-picture');"
                + "e.setAttribute('allowfullscreen','');}"
                + "var n=e;while(n&&n!==document.body){"
                + "if(n.style){n.style.setProperty('transform','none',"
                + "'important');n.style.setProperty('overflow','visible',"
                + "'important');}n=n.parentElement;}"
                + "return true;}"
                + "function tryPlay(){document.querySelectorAll('video')"
                + ".forEach(function(m){m.muted=!audible;"
                + "m.setAttribute('playsinline','');"
                + "if(m.paused){var p=m.play();"
                + "if(p&&p.catch)p.catch(function(){});}});"
                + "document.querySelectorAll('audio').forEach("
                + "function(m){m.muted=!audible;});"
                + "var btns=document.querySelectorAll("
                + "'button,[role=button],a');"
                + "for(var i=0;i<btns.length;i++){var b=btns[i];"
                + "var t=((b.getAttribute&&"
                + "(b.getAttribute('aria-label')||''))+' '"
                + "+(b.className||'')+' '+(b.textContent||''))"
                + ".toLowerCase();"
                + "if(/(^|\\s)(play|assistir|ao vivo|aovivo)(\\s|$)/"
                + ".test(t)&&area(b)>0&&area(b)<400000){"
                + "try{b.click();}catch(x){}break;}}}"
                + "function run(a){if(typeof a==='boolean')audible=a;"
                + "var e=pick();if(e){promote(e);tryPlay();}}"
                + "window.__mosaicoTvAberta=run;run(audible);"
                + "try{new MutationObserver(function(){run();})"
                + ".observe(document.documentElement,"
                + "{childList:true,subtree:true});}catch(x){}"
                + "setInterval(function(){run();},1500);})();";
    }
}
