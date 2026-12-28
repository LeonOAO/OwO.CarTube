package io.github.owo.cartube;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** 處理 HTML5 影片全螢幕與彈窗承接（導回主 WebView）；麥克風／相機權限一律拒絕。 */
class VideoChromeClient extends WebChromeClient {

    private static final long POPUP_CLEANUP_TIMEOUT_MS = 5000L;

    interface Host {
        void onEnterFullscreen(View view, CustomViewCallback callback);

        void onExitFullscreen();
    }

    private final Host host;
    /** 彈出視窗要導向被封鎖的網址時，用它提示「已封鎖」；可為 null（不提示）。 */
    private final GuardedWebViewClient.Listener blockListener;
    private Bitmap defaultPoster;

    VideoChromeClient(Host host) {
        this(host, null);
    }

    VideoChromeClient(Host host, GuardedWebViewClient.Listener blockListener) {
        this.host = host;
        this.blockListener = blockListener;
    }

    @Override
    public boolean onCreateWindow(final WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
        if (view == null || resultMsg == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) {
            return false;
        }
        final WebView temp = new WebView(view.getContext());
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final boolean[] handled = {false};
        final boolean[] destroyed = {false};

        final Runnable destroyTemp = new Runnable() {
            @Override
            public void run() {
                if (destroyed[0]) {
                    return;
                }
                destroyed[0] = true;
                handled[0] = true;
                mainHandler.removeCallbacksAndMessages(null);
                try {
                    temp.stopLoading();
                    temp.setWebViewClient(new WebViewClient());
                    temp.destroy();
                } catch (RuntimeException ignored) {
                }
            }
        };

        // 逾時保底清理，避免彈窗未觸發導覽造成暫存 WebView 洩漏
        mainHandler.postDelayed(destroyTemp, POPUP_CLEANUP_TIMEOUT_MS);

        temp.setWebViewClient(new WebViewClient() {
            private boolean handlePopupUrl(String url) {
                if (handled[0]) {
                    return true;
                }
                if (url == null || url.isEmpty() || "about:blank".equals(url)) {
                    return false;
                }
                handled[0] = true;
                UrlPolicy.Verdict verdict = UrlPolicy.check(url);
                if (verdict == UrlPolicy.Verdict.ALLOW) {
                    view.loadUrl(url);
                } else if (blockListener != null) {
                    blockListener.onBlocked(verdict, url);   // 不彈窗、不放行，只提示已封鎖
                }
                mainHandler.post(destroyTemp);
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) {
                    return false;
                }
                return handlePopupUrl(request.getUrl().toString());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handlePopupUrl(url);
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                handlePopupUrl(url);
            }
        });

        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(temp);
        resultMsg.sendToTarget();
        return true;
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        if (host != null) {
            host.onEnterFullscreen(view, callback);
        } else if (callback != null) {
            callback.onCustomViewHidden();
        }
    }

    @Override
    public void onHideCustomView() {
        if (host != null) {
            host.onExitFullscreen();
        }
    }

    @Override
    public Bitmap getDefaultVideoPoster() {
        // 重複使用單一 1x1 透明圖，避免部分 WebView 版本在沒有海報時出現預設播放圖示或崩潰。
        if (defaultPoster == null || defaultPoster.isRecycled()) {
            defaultPoster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        }
        return defaultPoster;
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        if (request != null) {
            request.deny();
        }
    }
}
