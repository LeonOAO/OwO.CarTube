package io.github.owo.cartube;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 產生桌面版 / 手機版 / 電視版 UA（純 Java，可單元測試）。
 *
 * - 電視版（TV）：維持 Leanback / Cobalt UA，供 youtube.com/tv 使用。
 * - 桌面版（desktop）：保留系統真實 Chromium 版本號，偽裝成 Linux 桌面版 Chrome（避免 Firefox UA 與 Chromium 引擎指紋衝突）。
 * - 手機版（mobile）：保留系統 WebView 預設 UA 並精準移除 "; wv" 與 "Version/4.0 " 標記。
 */
public final class UserAgents {

    private static final Pattern CHROME_VERSION = Pattern.compile("Chrome/(\\d+(?:\\.\\d+){0,3})");

    public static final String TV = "Mozilla/5.0 (PS4; Leanback Shell) Cobalt/26.lts.0-qa; compatible;";

    private UserAgents() {
    }

    /** 桌面版 UA：保留系統真實 Chrome 版本號，偽裝成 Linux 桌面版 Chrome。 */
    public static String desktop(String defaultUa) {
        if (defaultUa == null) {
            return null;
        }
        Matcher m = CHROME_VERSION.matcher(defaultUa);
        if (!m.find()) {
            return defaultUa;
        }
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/" + m.group(1) + " Safari/537.36";
    }

    /** 手機版 UA：精準移除 Android WebView 特有的 "; wv" 與 "Version/x.x " 標記，避免誤刪裝置型號字串。 */
    public static String mobile(String defaultUa) {
        if (defaultUa == null) {
            return null;
        }
        String cleaned = defaultUa.replaceAll(";\\s*wv\\b", "");
        cleaned = cleaned.replaceAll("Version/\\d+(?:\\.\\d+)*\\s*", "");
        cleaned = cleaned.replaceAll("\\s{2,}", " ").trim();
        return cleaned;
    }
}
