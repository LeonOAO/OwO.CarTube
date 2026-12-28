package io.github.owo.cartube;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 主框架導覽白名單（純 Java，可在 JVM 單元測試）。
 *
 * - 只允許 https（連接埠只能是預設或 443），並阻擋任何帶 userinfo（@）的網址。
 * - 允許 YouTube 網域、Google 登入頁（accounts.google.<合法國碼>）與少數登入相關網域。
 * - 其他一律擋下，不會轉交給其他 App。
 */
public final class UrlPolicy {

    public enum Verdict { ALLOW, BLOCK_SIGN_IN, BLOCK }

    /** 允許的網域（含其子網域）。 */
    private static final String[] ALLOWED_SUFFIXES = {
            "youtube.com",
            "youtu.be",
            "youtube-nocookie.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "oauth2.googleapis.com",
            "gds.google.com",
            "consent.google.com"
    };

    private UrlPolicy() {
    }

    public static Verdict check(String url) {
        if (url == null) {
            return Verdict.BLOCK;
        }
        String trimmed = url.trim();
        if (trimmed.equals("about:blank")) {
            return Verdict.ALLOW;
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            return Verdict.BLOCK;
        }
        if (uri.getRawUserInfo() != null) {
            return Verdict.BLOCK;
        }
        String scheme = uri.getScheme();
        if (scheme == null || !scheme.equalsIgnoreCase("https")) {
            return Verdict.BLOCK;
        }
        int port = uri.getPort();
        if (port != -1 && port != 443) {
            return Verdict.BLOCK;
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            return Verdict.BLOCK;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (isGoogleSignInHost(host)) {
            return Verdict.ALLOW;
        }
        for (String suffix : ALLOWED_SUFFIXES) {
            if (host.equals(suffix) || host.endsWith("." + suffix)) {
                return Verdict.ALLOW;
            }
        }
        return Verdict.BLOCK;
    }

    static boolean isGoogleSignInUrl(String url) {
        String host = extractHost(url);
        return host != null && isGoogleSignInHost(host);
    }

    static boolean isYouTubeAppUrl(String url) {
        String host = extractHost(url);
        if (host == null) {
            return false;
        }
        return host.equals("youtube.com")
                || (host.endsWith(".youtube.com") && !host.equals("accounts.youtube.com"));
    }

    private static String extractHost(String url) {
        if (url == null) {
            return null;
        }
        try {
            URI uri = new URI(url.trim());
            if (uri.getRawUserInfo() != null) {
                return null;
            }
            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                return null;
            }
            host = host.toLowerCase(Locale.ROOT);
            return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static boolean isGoogleSignInHost(String host) {
        if (host.equals("accounts.google.com")) {
            return true;
        }
        // 只允許 accounts.google.<2 碼合法國碼後綴>（例如 accounts.google.com.tw、accounts.google.co.jp、accounts.google.de）
        return host.matches("accounts\\.google\\.(com\\.[a-z]{2}|co\\.[a-z]{2}|[a-z]{2})");
    }
}
