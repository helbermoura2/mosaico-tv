package br.com.mosaicotv;

/**
 * Ícone de miniplayer no Cobalt (YouTube de TV): a foto do player na Fire TV
 * não traz esse ícone, então ele é injetado imediatamente antes do botão de
 * "dedo pra cima" (gostei), focável pelo controle remoto: seta para a
 * esquerda a partir do gostei foca o miniplayer, seta para a direita volta,
 * e OK/Enter aciona o mesmo Voltar nativo do Cobalt, que encolhe o vídeo
 * para o miniplayer sem sair da navegação.
 */
final class CobaltMiniplayer {
    private CobaltMiniplayer() {}

    static String script() {
        return """
            (function(){if(window.__mosaicoMiniplayer)return;window.__mosaicoMiniplayer=true;
            function isLike(el){var label=((el.getAttribute&&(el.getAttribute('aria-label')||el.getAttribute('title')))||'').toLowerCase();var tag=(el.tagName||'').toLowerCase();
            if(label.indexOf('não gostei')>=0||label.indexOf('nao gostei')>=0||label.indexOf('dislike')>=0||tag.indexOf('dislike')>=0)return false;
            return tag.indexOf('like-button')>=0||label==='gostei'||label.indexOf('gostei')>=0||label==='like'||label.indexOf('like')>=0;}
            function findLike(){var els=document.querySelectorAll('[aria-label],[title],[role="button"],button,yt-button-renderer,yt-icon-button,[class*="like"],[id*="like"]');for(var i=0;i<els.length;i++){if(isLike(els[i])){var r=els[i].getBoundingClientRect();if(r.width>0&&r.height>0)return els[i];}}return null;}
            function anchor(like){var el=like;while(el.parentElement&&el.parentElement.children.length===1&&el.parentElement!==document.body)el=el.parentElement;return el;}
            function ensureStyle(){if(document.getElementById('mosaico-miniplayer-style'))return;var s=document.createElement('style');s.id='mosaico-miniplayer-style';
            s.textContent='#mosaico-miniplayer{width:56px;height:56px;flex:0 0 auto;display:inline-flex;align-items:center;justify-content:center;margin-right:8px;padding:0;border:0;border-radius:50%;background:transparent;color:#fff;cursor:pointer;outline:none}'
            +'#mosaico-miniplayer:focus{background:#fff;color:#000;box-shadow:0 0 0 3px #fff}'
            +'#mosaico-miniplayer svg{width:30px;height:30px;pointer-events:none}';
            (document.head||document.documentElement).appendChild(s);}
            function tick(){var route=(location.pathname||'')+(location.hash||'');if(route.indexOf('/watch')<0&&route.indexOf('watch?v=')<0)return;var like=findLike();if(!like)return;var a=anchor(like);var existing=document.getElementById('mosaico-miniplayer');
            if(existing&&existing.nextElementSibling===a)return;if(existing)existing.remove();ensureStyle();
            var btn=document.createElement('button');btn.id='mosaico-miniplayer';btn.type='button';btn.tabIndex=0;
            btn.setAttribute('aria-label','Miniplayer');btn.title='Miniplayer';
            btn.innerHTML='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="2"/><rect x="12.5" y="12" width="6" height="4.5" fill="currentColor" stroke="none"/></svg>';
            btn.addEventListener('click',function(e){e.preventDefault();e.stopPropagation();window.history.back();});
            btn.addEventListener('keydown',function(e){if(e.key==='Enter'||e.key===' '){e.preventDefault();e.stopPropagation();window.history.back();}
            else if(e.key==='ArrowRight'){e.preventDefault();e.stopPropagation();if(like.focus)like.focus();}});
            a.parentElement.insertBefore(btn,a);}
            document.addEventListener('keydown',function(e){if(e.key!=='ArrowLeft')return;var btn=document.getElementById('mosaico-miniplayer');if(!btn)return;
            var like=findLike();var active=document.activeElement;
            if(like&&active&&(active===like||like.contains(active)||anchor(like).contains(active))){e.preventDefault();e.stopPropagation();btn.focus();}},true);
            setInterval(tick,1000);;(function(){if(window.__mosaicoMiniFallback)return;window.__mosaicoMiniFallback=1;setInterval(function(){var v=document.querySelector("video");var b=document.getElementById("mosaico-miniplayer-fallback");var m=document.getElementById("mosaico-miniplayer");var watch=location.href.indexOf("watch")>=0||(v&&v.currentTime>0);if(!v||!watch||(m&&m.style.display!=="none")){if(b)b.style.display="none";return;}if(!b){b=document.createElement("button");b.id="mosaico-miniplayer-fallback";b.textContent="Miniplayer";b.setAttribute("aria-label","Miniplayer");b.style.cssText="position:fixed;left:24px;bottom:96px;z-index:2147483647;background:rgba(0,0,0,.78);color:#fff;border:2px solid #fff;border-radius:8px;padding:10px 14px;font-size:20px";b.onclick=function(){history.back();};document.body.appendChild(b);}b.style.display="block";},1000);})();tick();})();
            """;
    }
}
