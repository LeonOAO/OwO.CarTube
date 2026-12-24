package io.github.owo.cartube;

/** 所有畫面文字集中在這裡，要改字只改這一個檔。 */
final class Texts {

    private Texts() {
    }

    static final String APP_NAME = "OwO CarTube";

    // ---- 車機端 ----
    static final String BAR_BACK = "返回";
    static final String BAR_TV = "TV 版";
    static final String BAR_WEB = "網頁版";
    static final String BAR_RELOAD = "重新整理";
    static final String UA_DESKTOP = "桌面 UA";
    static final String UA_MOBILE = "手機 UA";
    static final String MENU_BUTTON = "☰";

    static final String TOAST_SIGN_IN = "已封鎖 Google 登入頁。請在手機登入：手機開啟 youtube.com/activate 輸入電視代碼";
    static final String TOAST_BLOCKED = "已阻擋非 YouTube 網址";
    static final String TOAST_RENDERER = "網頁程序已重啟";

    // ---- 手機端 ----

    static final String PHONE_LOGIN_TITLE = "登入 YouTube（電視代碼）";
    static final String PHONE_LOGIN_BODY =
            "1. 按「索取登入代碼」，登入取得代碼。\n"
                    + "2. 按「開啟輸入代碼頁」，輸入代碼並登入。\n"
                    + "3. 按「重新整理」，確認已登入成功。";
    static final String PHONE_BTN_LOAD_TV = "索取登入代碼";
    static final String PHONE_BTN_ACTIVATE = "開啟輸入代碼頁";
    static final String PHONE_BTN_RELOAD = "重新整理";
    static final String PHONE_BTN_LOGOUT = "登出並清除登入資料";
    static final String PHONE_LOGOUT_DONE = "已清除 Cookie 與網站資料";
    static final String PHONE_NO_BROWSER = "找不到可開啟網址的瀏覽器";
    static final String PHONE_TEST_TITLE = "網頁版測試";
    static final String PHONE_BTN_OPEN_WEB = "開啟網頁版";
    static final String PHONE_MODE_DESKTOP = "目前：電腦版";
    static final String PHONE_MODE_MOBILE = "目前：手機版";

    static final String PHONE_SAFETY_TITLE = "免責聲明";
    static final String PHONE_SAFETY_BODY =
            "• 本 App 為個人自行開發的非官方工具，與 Google、YouTube、Android Auto 無關，"
                    + "也未獲其授權或背書；YouTube 為 Google 的商標。\n"
                    + "• 本 App 不會偵測車輛是否行駛，也不會自動停止播放。請只在停車時使用；"
                    + "行駛中操作所造成的任何事故、傷害或罰則，由使用者自行負責。\n"
                    + "• 使用 YouTube 須遵守其服務條款。以非官方方式存取可能違反條款，"
                    + "並可能導致帳號受到限制，風險由使用者自行承擔。\n"
                    + "• Google 官方的 Android Auto 目前不開放第三方影片 App；"
                    + "本 App 可能因 Android Auto、Google Play 服務或 YouTube 更新而隨時失效，不保證能持續使用。\n"
                    + "• 本 App 依「現狀」提供，不附帶任何明示或默示的保證；"
                    + "對於使用或無法使用本 App 所造成的任何損失，作者不負任何責任。";
}
