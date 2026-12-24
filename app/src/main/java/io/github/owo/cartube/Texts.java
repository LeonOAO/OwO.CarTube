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

    static final String TOAST_SIGN_IN = "請在手機登入：手機開啟 youtube.com/activate 輸入電視代碼";
    static final String TOAST_BLOCKED = "已阻擋非 YouTube 網址";
    static final String TOAST_RENDERER = "網頁程序已重啟";

    // ---- 手機端 ----
    static final String PHONE_SUBTITLE = "在 Android Auto 看 YouTube｜無遙測、無分析、無廣告 SDK";

    static final String PHONE_LOGIN_TITLE = "① 登入 YouTube（電視代碼）";
    static final String PHONE_LOGIN_BODY =
            "Google 不允許在內嵌 WebView 輸入帳密，所以改用 YouTube 的電視代碼登入：\n"
                    + "1. 按「載入 TV 版」，在畫面的選單選「登入」，會出現一組代碼。\n"
                    + "2. 按「開啟輸入代碼頁」，在手機瀏覽器登入並輸入代碼。\n"
                    + "3. 回到這裡重新整理，確認已顯示你的帳號。車機端會共用這個登入。";
    static final String PHONE_BTN_LOAD_TV = "載入 TV 版";
    static final String PHONE_BTN_ACTIVATE = "開啟輸入代碼頁";
    static final String PHONE_BTN_RELOAD = "重新整理";
    static final String PHONE_BTN_LOGOUT = "登出並清除登入資料";
    static final String PHONE_LOGOUT_DONE = "已清除 Cookie 與網站資料";
    static final String PHONE_NO_BROWSER = "找不到可開啟網址的瀏覽器";

    static final String PHONE_SAFETY_TITLE = "安全與隱私";
    static final String PHONE_SAFETY_BODY =
            "• 只有 INTERNET 權限；沒有 Firebase、Realm、推播、廣告 ID、定位或電話權限。\n"
                    + "• 已停用車機感測器檢查。\n"
                    + "• 只允許 YouTube 網域，其他網址一律阻擋。\n"
                    + "• Google 官方的 Android Auto 目前不開放第三方影片 App，"
                    + "本 App 屬非官方作法，可能因 Android Auto 更新而失效。";
}
