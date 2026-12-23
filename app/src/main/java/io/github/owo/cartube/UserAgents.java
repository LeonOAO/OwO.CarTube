package io.github.owo.cartube;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 由系統 WebView 的預設 UA 產生「桌面版 Chrome」UA（純 Java，可單元測試）。
 *
 * 用途只有一個：讓 YouTube 的電視／桌面版介面在車機大螢幕上正常排版。
 * 本 App 不會在 WebView 內登入 Google，所以這不是用來繞過 Google 的登入限制。
 */
public final class UserAgents {

    private static final Pattern CHROME_VERSION = Pattern.compile("Chrome/(\\d+(?:\\.\\d+){0,3})");

    private UserAgents() {
    }

    /** 找不到 Chrome 版本時原樣回傳，不猜測。 */
    public static String desktop(String defaultUa) {
        if (defaultUa == null) {
            return null;
        }
        Matcher m = CHROME_VERSION.matcher(defaultUa);
        if (!m.find()) {
            return defaultUa;
        }
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                + m.group(1) + " Safari/537.36";
    }
}
