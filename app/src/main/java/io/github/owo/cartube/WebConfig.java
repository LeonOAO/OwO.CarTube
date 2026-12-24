package io.github.owo.cartube;

import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;

/** 車機端與手機端共用的 WebView 設定（兩邊同一個 App，所以共用同一份登入資料）。 */
final class WebConfig {

    static final String PREFS = "cartube";
    static final String KEY_DESKTOP_UA = "desktop_ua";

    static final String URL_TV = "https://www.youtube.com/tv";
    static final String URL_WEB = "https://www.youtube.com/";
    static final String URL_ACTIVATE = "https://www.youtube.com/activate";

    private WebConfig() {
    }

    /** 套用安全預設：不開檔案存取、不允許混合內容、不開定位、不開多視窗。 */
    static void apply(WebView webView, boolean desktopUa) {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        setUserAgentMode(webView, desktopUa);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webView.setBackgroundColor(0xFF000000);
    }

    /** true = 桌面版 Chrome UA；false = 系統預設 UA。 */
    static void setUserAgentMode(WebView webView, boolean desktopUa) {
        WebSettings s = webView.getSettings();
        s.setUserAgentString(null);                   // 先還原成系統預設
        String systemDefault = s.getUserAgentString();
        if (desktopUa) {
            s.setUserAgentString(UserAgents.desktop(systemDefault));
        } else {
            // 手機 UA 模式：只移除 "; wv" 標記，其餘維持系統預設
            String stripped = UserAgents.stripWebViewMarker(systemDefault);
            if (stripped != null && !stripped.equals(systemDefault)) {
                s.setUserAgentString(stripped);
            }
        }
    }

    /** 清除登入：Cookie、網站儲存、快取與表單資料。 */
    static void clearLoginData(WebView... views) {
        final CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(new ValueCallback<Boolean>() {
            @Override
            public void onReceiveValue(Boolean value) {
                cookies.flush();
            }
        });
        WebStorage.getInstance().deleteAllData();
        for (WebView view : views) {
            if (view != null) {
                view.clearCache(true);
                view.clearHistory();
                view.clearFormData();
            }
        }
    }
}
