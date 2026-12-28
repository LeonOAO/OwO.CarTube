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

    /** 套用安全預設：不開檔案存取、不允許混合內容、不開定位；多視窗由 VideoChromeClient 攔截導回主 WebView。 */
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

    /** true = 同版本桌面版 Chrome UA；false = 去除 wv 標記的手機版 UA。 */
    static void setUserAgentMode(WebView webView, boolean desktopUa) {
        WebSettings s = webView.getSettings();
        s.setUserAgentString(null);                   // 先還原成系統預設
        String systemDefault = s.getUserAgentString();
        if (desktopUa) {
            s.setUserAgentString(UserAgents.desktop(systemDefault));
        } else {
            s.setUserAgentString(UserAgents.mobile(systemDefault));
        }
    }

    /** 判斷網址是否屬於 YouTube TV 版路徑（含 /tv#/... 或 /tv?...）。 */
    static boolean isTvUrl(String url) {
        if (url == null) {
            return false;
        }
        return url.equals(URL_TV)
                || url.startsWith(URL_TV + "/")
                || url.startsWith(URL_TV + "?")
                || url.startsWith(URL_TV + "#");
    }

    /**
     * 載入網址並選好 UA：載入 TV 版時使用電視型態 UA；其他網址依使用者選的模式
     * （桌面 UA／手機 UA）。UA 是整個 WebView 共用的，所以每次載入前都要先設定。
     */
    static void loadUrl(WebView webView, String url, boolean desktopUa) {
        if (isTvUrl(url)) {
            webView.getSettings().setUserAgentString(UserAgents.TV);
        } else {
            setUserAgentMode(webView, desktopUa);
        }
        webView.loadUrl(url);
    }

    /** 目前這個 WebView 是否正以電視型態 UA 運作（用來避免切換桌面／手機 UA 時把 TV 版切壞）。 */
    static boolean isTvUserAgent(WebView webView) {
        return webView != null && UserAgents.TV.equals(webView.getSettings().getUserAgentString());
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
