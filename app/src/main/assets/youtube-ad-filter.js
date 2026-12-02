(() => {
    'use strict';
    if (window.__mosaicoFilterInstalled) return;
    window.__mosaicoFilterInstalled = true;

    const adCards = [
        'ytd-ad-slot-renderer',
        'ytd-in-feed-ad-layout-renderer',
        'ytd-display-ad-renderer',
        'ytm-promoted-sparkles-web-renderer',
        '.ytp-ad-overlay-container'
    ];
    const style = document.createElement('style');
    style.textContent = adCards.join(',') + '{display:none!important}';
    (document.head || document.documentElement).appendChild(style);

    const skipControls = '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, ytlr-skip-ad-button-renderer button';
    const skipVisibleAd = () => {
        const control = document.querySelector(skipControls);
        if (control && !control.disabled && control.getClientRects().length) control.click();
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
})();
