package io.github.owo.cartube;

import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** 只放行 YouTube 主框架導覽；其餘回報給 Listener，不轉交其他 App。 */
class GuardedWebViewClient extends WebViewClient {

    interface Listener {
        void onBlocked(UrlPolicy.Verdict verdict, String url);

        void onRendererGone();
    }

    private final Listener listener;

    GuardedWebViewClient(Listener listener) {
        this.listener = listener;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        if (!request.isForMainFrame()) {
            return false;
        }
        return !isAllowed(request.getUrl().toString());
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean shouldOverrideUrlLoading(WebView view, String url) {
        return !isAllowed(url);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        CookieManager.getInstance().flush();
    }

    @Override
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        listener.onRendererGone();
        return true;   // 已處理，避免整個 App 被系統砍掉
    }

    private boolean isAllowed(String url) {
        UrlPolicy.Verdict verdict = UrlPolicy.check(url);
        if (verdict == UrlPolicy.Verdict.ALLOW) {
            return true;
        }
        listener.onBlocked(verdict, url);
        return false;
    }
}
