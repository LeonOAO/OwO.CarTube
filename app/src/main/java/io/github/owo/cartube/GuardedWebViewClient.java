package io.github.owo.cartube;

import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** 只放行白名單內的主框架導覽；其餘回報給 Listener，不轉交其他 App。 */
class GuardedWebViewClient extends WebViewClient {

    interface Listener {
        void onBlocked(UrlPolicy.Verdict verdict, String url);

        void onRendererGone();

        void onPageFinished(String url);
    }

    private final Listener listener;
    private boolean tempMobileForSignIn;

    GuardedWebViewClient(Listener listener) {
        this.listener = listener;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        if (request == null || !request.isForMainFrame() || request.getUrl() == null) {
            return false;
        }
        return handleNavigation(view, request.getUrl().toString());
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean shouldOverrideUrlLoading(WebView view, String url) {
        return handleNavigation(view, url);
    }

    private boolean handleNavigation(WebView view, String url) {
        UrlPolicy.Verdict verdict = UrlPolicy.check(url);
        if (verdict != UrlPolicy.Verdict.ALLOW) {
            if (listener != null) {
                listener.onBlocked(verdict, url);
            }
            return true;
        }

        // TV 版維持電視型態 UA，不做網頁登入 UA 切換
        if (!WebConfig.isTvUserAgent(view)) {
            boolean preferredDesktop = view.getContext()
                    .getSharedPreferences(WebConfig.PREFS, Context.MODE_PRIVATE)
                    .getBoolean(WebConfig.KEY_DESKTOP_UA, false);

            if (UrlPolicy.isGoogleSignInUrl(url)) {
                if (!tempMobileForSignIn && preferredDesktop) {
                    tempMobileForSignIn = true;
                    WebConfig.setUserAgentMode(view, false);
                    view.loadUrl(url);
                    return true;
                }
            } else if (tempMobileForSignIn && UrlPolicy.isYouTubeAppUrl(url)) {
                tempMobileForSignIn = false;
                if (preferredDesktop) {
                    WebConfig.setUserAgentMode(view, true);
                    view.loadUrl(url);
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        CookieManager.getInstance().flush();
        if (listener != null) {
            listener.onPageFinished(url);
        }
    }

    @Override
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        if (listener != null) {
            listener.onRendererGone();
        }
        return true;   // 已處理，避免整個 App 被系統砍掉
    }
}
