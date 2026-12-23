package io.github.owo.cartube;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 主框架導覽白名單（純 Java，可在 JVM 單元測試）。
 *
 * - 只允許 https（連接埠只能是預設或 443）。
 * - 只允許 YouTube 網域；其他一律擋下，不會轉交給其他 App。
 * - Google 登入頁單獨分類：車機內嵌 WebView 無法也不應該登入，
 *   改引導使用者到手機瀏覽器用「電視代碼」登入。
 */
public final class UrlPolicy {

    public enum Verdict { ALLOW, BLOCK_SIGN_IN, BLOCK }

    /** 允許的網域（含其子網域）。 */
    private static final String[] ALLOWED_SUFFIXES = {
            "youtube.com", "youtu.be", "youtube-nocookie.com"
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
        if (host.equals("accounts.google.com") || host.startsWith("accounts.google.")) {
            return Verdict.BLOCK_SIGN_IN;
        }
        for (String suffix : ALLOWED_SUFFIXES) {
            if (host.equals(suffix) || host.endsWith("." + suffix)) {
                return Verdict.ALLOW;
            }
        }
        return Verdict.BLOCK;
    }
}
