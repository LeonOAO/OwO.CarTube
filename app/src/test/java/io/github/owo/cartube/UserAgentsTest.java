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
    public void desktopUsesMatchingChromeAndDropsWebViewMarkers() {
        String ua = UserAgents.desktop(WEBVIEW_UA);
        assertEquals(
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/120.0.6099.230 Safari/537.36",
                ua
        );
        assertTrue(ua.contains("Chrome/120.0.6099.230"));
        assertFalse(ua.contains("Mobile"));
        assertFalse(ua.contains("wv"));
        assertFalse(ua.contains("Android"));
        assertFalse(ua.contains("Pixel"));
    }

    @Test
    public void mobileDropsWebViewMarkersAndKeepsChrome() {
        String ua = UserAgents.mobile(WEBVIEW_UA);
        assertFalse(ua.contains("; wv"));
        assertFalse(ua.contains("Version/4.0"));
        assertTrue(ua.contains("Chrome/120.0.6099.230"));
        assertTrue(ua.contains("Mobile"));
    }

    @Test
    public void mobilePreservesDeviceModelContainingWv() {
        String uaWithWvModel =
                "Mozilla/5.0 (Linux; Android 14; Model-wv900 Build/UP1A.231105.001; wv) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 Mobile Safari/537.36";
        String ua = UserAgents.mobile(uaWithWvModel);
        assertTrue(ua.contains("Model-wv900"));
        assertFalse(ua.contains("; wv"));
    }

    @Test
    public void tvUserAgentLooksLikeALeanbackClientAndLeaksNothing() {
        assertTrue(UserAgents.TV.startsWith("Mozilla/5.0 (PS4; Leanback Shell)"));
        assertTrue(UserAgents.TV.contains("Cobalt/"));
        assertFalse(UserAgents.TV.contains("Android"));
        assertFalse(UserAgents.TV.contains("wv"));
        assertFalse(UserAgents.TV.contains("Pixel"));
    }

    @Test
    public void unknownUaIsReturnedUnchanged() {
        assertEquals("SomethingElse/1.0", UserAgents.desktop("SomethingElse/1.0"));
        assertNull(UserAgents.desktop(null));
        assertNull(UserAgents.mobile(null));
    }
}
