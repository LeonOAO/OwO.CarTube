package io.github.owo.cartube;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 產生桌面版 / 手機版 / 電視版 UA（純 Java，可單元測試）。
 *
 * - 電視版（TV）：維持 Leanback / Cobalt UA，供 youtube.com/tv 使用。
 * - 桌面版（desktop）：使用標準 Linux 桌面 Firefox UA，避開 Chrome WebView 的 wv / Client Hints 檢查。
 * - 手機版（mobile）：保留系統 WebView 預設 UA 並移除 "; wv" 與 "Version/4.0 " 標記。
 */
public final class UserAgents {

    private static final Pattern CHROME_VERSION = Pattern.compile("Chrome/(\\d+(?:\\.\\d+){0,3})");

    public static final String TV = "Mozilla/5.0 (PS4; Leanback Shell) Cobalt/26.lts.0-qa; compatible;";
    public static final String DESKTOP_FIREFOX = "Mozilla/5.0 (X11; Linux x86_64; rv:128.0) Gecko/20100101 Firefox/128.0";

    private UserAgents() {
    }

    /** 桌面版 UA：統一使用標準桌面 Firefox UA，避免 WebView 特徵觸發不安全瀏覽器阻擋。 */
    public static String desktop(String defaultUa) {
        if (defaultUa == null) {
            return null;
        }
        if (!CHROME_VERSION.matcher(defaultUa).find()) {
            return defaultUa;
        }
        return DESKTOP_FIREFOX;
    }

    /** 手機版 UA：移除 Android WebView 特有的 "; wv" 與 "Version/x.x " 標記。 */
    public static String mobile(String defaultUa) {
        if (defaultUa == null) {
            return null;
        }
        String cleaned = defaultUa.replace("; wv", "").replace("wv", "");
        cleaned = cleaned.replaceAll("Version/\\d+(?:\\.\\d+)*\\s*", "");
        cleaned = cleaned.replaceAll("\\s{2,}", " ").trim();
        return cleaned;
    }
}
