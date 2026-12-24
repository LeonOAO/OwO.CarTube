package io.github.owo.cartube;

import android.graphics.Bitmap;
import android.os.Message;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** 處理 HTML5 影片全螢幕與彈窗承接（導回主 WebView）；麥克風／相機權限一律拒絕。 */
class VideoChromeClient extends WebChromeClient {

    interface Host {
        void onEnterFullscreen(View view, CustomViewCallback callback);

        void onExitFullscreen();
    }

    private final Host host;
    /** 彈出視窗要導向被封鎖的網址時，用它提示「已封鎖」；可為 null（不提示）。 */
    private final GuardedWebViewClient.Listener blockListener;

    VideoChromeClient(Host host) {
        this(host, null);
    }

    VideoChromeClient(Host host, GuardedWebViewClient.Listener blockListener) {
        this.host = host;
        this.blockListener = blockListener;
    }

    @Override
    public boolean onCreateWindow(final WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
        WebView temp = new WebView(view.getContext());
        temp.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                UrlPolicy.Verdict verdict = UrlPolicy.check(url);
                if (verdict == UrlPolicy.Verdict.ALLOW) {
                    view.loadUrl(url);
                } else if (blockListener != null) {
                    blockListener.onBlocked(verdict, url);   // 不彈窗、不放行，只提示已封鎖
                }
                v.destroy();
                return true;
            }
        });
        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(temp);
        resultMsg.sendToTarget();
        return true;
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        host.onEnterFullscreen(view, callback);
    }

    @Override
    public void onHideCustomView() {
        host.onExitFullscreen();
    }

    @Override
    public Bitmap getDefaultVideoPoster() {
        // 回傳 1x1 透明圖，避免部分 WebView 版本在沒有海報時出現預設播放圖示或崩潰。
        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        request.deny();
    }
}
