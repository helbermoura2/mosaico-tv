browser.webRequest.onBeforeRequest.addListener(
    request => {
        try {
            const origin = new URL(request.documentUrl || request.originUrl);
            return { cancel: origin.protocol === 'https:'
                && (origin.hostname === 'youtube.com' || origin.hostname.endsWith('.youtube.com')) };
        } catch {
            return { cancel: false };
        }
    },
    {
        urls: [
            'https://*.doubleclick.net/*',
            'https://*.googlesyndication.com/*',
            'https://*.googleadservices.com/*'
        ],
        types: ['sub_frame', 'script', 'image', 'xmlhttprequest', 'media', 'other']
    },
    ['blocking']
);
