package io.github.owo.cartube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UserAgentsTest {

    private static final String WEBVIEW_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UP1A.231105.001; wv) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 Mobile Safari/537.36";

    @Test
    public void desktopKeepsChromeVersionAndDropsMobileMarkers() {
        String ua = UserAgents.desktop(WEBVIEW_UA);
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/120.0.6099.230 Safari/537.36", ua);
        assertFalse(ua.contains("Mobile"));
        assertFalse(ua.contains("wv"));
        assertFalse(ua.contains("Android"));
        assertFalse(ua.contains("Pixel"));   // 不外洩機型
        assertTrue(ua.contains("Chrome/120.0.6099.230"));
    }

    @Test
    public void stripWebViewMarkerRemovesOnlyWv() {
        assertEquals("Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UP1A.231105.001) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 Mobile Safari/537.36",
                UserAgents.stripWebViewMarker(WEBVIEW_UA));
        assertEquals("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36",
                UserAgents.stripWebViewMarker(
                        "Mozilla/5.0 (Linux; Android 10; K; wv) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"));
        assertEquals("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36",
                UserAgents.stripWebViewMarker("Mozilla/5.0 (Linux; Android 14; wv) AppleWebKit/537.36"));
        assertEquals("(Linux; Android 14; x)", UserAgents.stripWebViewMarker("(Linux; Android 14; wv; x)"));
    }

    @Test
    public void stripWebViewMarkerKeepsEverythingElse() {
        String ua = UserAgents.stripWebViewMarker(WEBVIEW_UA);
        assertFalse(ua.contains("wv"));
        assertTrue(ua.contains("Version/4.0"));
        assertTrue(ua.contains("Mobile Safari"));
        assertTrue(ua.contains("Chrome/120.0.6099.230"));
        // 沒有標記、或名稱剛好以 wv 開頭的字樣，都不能被誤刪
        String plain = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36";
        assertEquals(plain, UserAgents.stripWebViewMarker(plain));
        assertEquals("(Linux; Android 14; wvx)", UserAgents.stripWebViewMarker("(Linux; Android 14; wvx)"));
        assertNull(UserAgents.stripWebViewMarker(null));
    }

    @Test
    public void tvUserAgentLooksLikeALeanbackClientAndLeaksNothing() {
        assertTrue(UserAgents.TV.startsWith("Mozilla/5.0 (PS4; Leanback Shell)"));
        assertTrue(UserAgents.TV.contains("Cobalt/"));
        assertFalse(UserAgents.TV.contains("Android"));   // 不外洩手機系統
        assertFalse(UserAgents.TV.contains("wv"));
        assertFalse(UserAgents.TV.contains("Pixel"));     // 不外洩機型
    }

    @Test
    public void unknownUaIsReturnedUnchanged() {
        assertEquals("SomethingElse/1.0", UserAgents.desktop("SomethingElse/1.0"));
        assertNull(UserAgents.desktop(null));
    }
}
