package io.github.owo.cartube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UrlPolicyTest {

    private static void assertVerdict(UrlPolicy.Verdict expected, String url) {
        assertEquals(url, expected, UrlPolicy.check(url));
    }

    private static void assertNotAllowed(String url) {
        assertTrue(url, UrlPolicy.check(url) != UrlPolicy.Verdict.ALLOW);
    }

    @Test
    public void youtubeHostsAreAllowed() {
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://www.youtube.com/tv");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://youtube.com/");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://m.youtube.com/watch?v=abc");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://youtu.be/abc");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://consent.youtube.com/m?continue=x");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://WWW.YOUTUBE.COM/tv");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://www.youtube.com:443/tv");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://www.youtube.com./tv");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "about:blank");
    }

    @Test
    public void googleSignInPagesAreAllowed() {
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://accounts.google.com/signin/v2/identifier");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://accounts.google.com.tw/ServiceLogin");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://accounts.google.co.jp/");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://accounts.google.de/");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://ACCOUNTS.GOOGLE.COM/");
    }

    @Test
    public void googleSignInLookalikesAreNeverAllowed() {
        assertNotAllowed("https://accounts.google.evil.com/");
        assertNotAllowed("https://accounts.google.com.evil.com/");
        assertNotAllowed("https://foo.accounts.google.com/");
        assertNotAllowed("https://accounts.google.abc/");
    }

    @Test
    public void otherAccountHostsKeepWorking() {
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://accounts.youtube.com/accounts/SetSID");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://myaccount.google.com/");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://gds.google.com/");
        assertVerdict(UrlPolicy.Verdict.ALLOW, "https://consent.google.com/");
    }

    @Test
    public void youtubeAppUrlExcludesAccountsYoutube() {
        assertTrue(UrlPolicy.isYouTubeAppUrl("https://www.youtube.com/"));
        assertTrue(UrlPolicy.isYouTubeAppUrl("https://m.youtube.com/watch?v=abc"));
        assertFalse(UrlPolicy.isYouTubeAppUrl("https://accounts.youtube.com/accounts/SetSID"));
    }

    @Test
    public void lookalikeAndOtherHostsAreBlocked() {
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://evil.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://notyoutube.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://youtube.com.evil.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://evil.com/youtube.com");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://www.google.com/");
    }

    @Test
    public void userinfoTrickIsBlocked() {
        // 不論主機在左或右，帶 userinfo（@）一律封鎖
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://youtube.com@evil.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://www.youtube.com:pass@evil.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://evil.com@www.youtube.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://user:pass@www.youtube.com/");
    }

    @Test
    public void nonHttpsAndOddPortsAreBlocked() {
        assertVerdict(UrlPolicy.Verdict.BLOCK, "http://www.youtube.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://www.youtube.com:8443/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "intent://scan/#Intent;scheme=zxing;end");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "market://details?id=com.example");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "file:///sdcard/x.html");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "javascript:alert(1)");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "data:text/html,hi");
    }

    @Test
    public void malformedInputIsBlocked() {
        assertVerdict(UrlPolicy.Verdict.BLOCK, null);
        assertVerdict(UrlPolicy.Verdict.BLOCK, "");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://exa mple.com/");
        assertVerdict(UrlPolicy.Verdict.BLOCK, "https://youtube.com\\@evil.com/");
    }
}
