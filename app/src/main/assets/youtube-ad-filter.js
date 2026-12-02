(() => {
    'use strict';
    if (window.__mosaicoFilterInstalled) return;
    window.__mosaicoFilterInstalled = true;

    const adFields = new Set(['adPlacements', 'adSlots', 'playerAds', 'adBreakParams']);
    const adCards = new Set([
        'adSlotRenderer', 'displayAdRenderer', 'promotedSparklesWebRenderer',
        'compactPromotedVideoRenderer', 'inFeedAdLayoutRenderer', 'videoDisplayAdRenderer',
        'playerSurveyRenderer'
    ]);
    const sanitize = (root) => {
        const pending = [root];
        while (pending.length) {
            const value = pending.pop();
            if (!value || typeof value !== 'object') continue;
            if (Array.isArray(value)) {
                for (let i = value.length - 1; i >= 0; i--) {
                    const item = value[i];
                    const content = item && (item.richItemRenderer?.content || item);
                    if (content && Object.keys(content).some(key => adCards.has(key))) value.splice(i, 1);
                    else pending.push(item);
                }
                continue;
            }
            for (const key of Object.keys(value)) {
                if (adFields.has(key) || adCards.has(key)) delete value[key];
                else pending.push(value[key]);
            }
        }
        return root;
    };

    const parse = JSON.parse;
    JSON.parse = function (text, reviver) {
        if (typeof text !== 'string' || !/"(?:adPlacements|adSlots|playerAds|adBreakParams|adSlotRenderer|displayAdRenderer|promotedSparklesWebRenderer|compactPromotedVideoRenderer|inFeedAdLayoutRenderer|videoDisplayAdRenderer|playerSurveyRenderer)"\s*:/.test(text)) {
            return parse.call(this, text, reviver);
        }
        if (typeof reviver === 'function') return parse.call(this, text, reviver);
        return sanitize(parse.call(this, text));
    };

    const readJson = Response.prototype.json;
    Response.prototype.json = function () {
        const endpoint = this.url;
        if (!endpoint || !/^https:\/\/(?:[a-z0-9-]+\.)*youtube\.com\/youtubei\/v1\//i.test(endpoint)) {
            return readJson.call(this);
        }
        return readJson.call(this).then(sanitize);
    };

    const attach = () => {
        const style = document.createElement('style');
        style.textContent = [
            'ytd-ad-slot-renderer', 'ytd-in-feed-ad-layout-renderer', 'ytd-display-ad-renderer',
            'ytm-promoted-sparkles-web-renderer', 'ytlr-ad-slot-renderer',
            'ytlr-display-ad-renderer', 'ytlr-promoted-video-renderer',
            '.ytp-ad-overlay-container'
        ].join(',') + '{display:none!important}'
            + 'video:fullscreen{object-fit:contain!important}';
        (document.head || document.documentElement).appendChild(style);

        const skipControls = [
            '.ytp-ad-skip-button', '.ytp-ad-skip-button-modern',
            'ytlr-skip-ad-button-renderer button'
        ].join(',');
        let lastControl;
        const skipVisibleAd = () => {
            const control = document.querySelector(skipControls);
            if (control && !control.disabled && control.getClientRects().length) {
                if (control !== lastControl) {
                    lastControl = control;
                    control.click();
                }
            } else {
                lastControl = undefined;
            }
        };
        let queued = false;
        new MutationObserver(() => {
            if (queued) return;
            queued = true;
            requestAnimationFrame(() => {
                queued = false;
                skipVisibleAd();
            });
        }).observe(document.documentElement, {childList: true, subtree: true});
        skipVisibleAd();
    };
    if (document.documentElement) attach();
    else document.addEventListener('DOMContentLoaded', attach, {once: true});
})();
