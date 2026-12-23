package io.github.owo.cartube;

/** 所有畫面文字集中在這裡，要改字只改這一個檔。 */
final class Texts {

    private Texts() {
    }

    static final String APP_NAME = "OwO CarTube";

    // ---- 車機端 ----
    static final String GATE_TITLE_DRIVING = "行車中，影片已暫停";
    static final String GATE_HINT_DRIVING = "車輛停妥後會自動解除，請再按一次播放。";
    static final String GATE_TITLE_WAIT = "等待車輛狀態…";
    static final String GATE_HINT_WAIT = "收到車輛狀態之前不會載入或播放影片。";
    static final String GATE_REASON_PREFIX = "判斷依據：";
    static final String GATE_NO_SENSORS = "此車機沒有提供行車狀態或駐車煞車，無法確認是否停車，因此不播放。";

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
    static final String PHONE_SUBTITLE = "在 Android Auto 停車時看 YouTube｜無遙測、無分析、無廣告 SDK";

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

    static final String PHONE_AA_TITLE = "② 讓 Android Auto 顯示本 App";
    static final String PHONE_AA_BODY =
            "1. 安裝本 App 時必須讓系統記錄「安裝來源 = Google Play」，Android Auto 才會接受。"
                    + "建議用 UnknownAuto（開源、離線，需先啟動 Shizuku）選本 APK 安裝。"
                    + "AAAD 只能安裝它自己清單內的 App，通常無法安裝自行建置的 APK。\n"
                    + "2. 手機設定 → Android Auto → 最下方連按「版本」10 次，開啟開發人員設定。\n"
                    + "3. 右上角 ⋮ → 開發人員設定 → 勾選「未知來源」。\n"
                    + "4. 連接車機，到 Android Auto 的「自訂啟動器」勾選 OwO CarTube。\n"
                    + "5. 找不到圖示時，先完全關閉 Android Auto 再重新連線。\n"
                    + "6. 之後更新必須用同一把簽章金鑰，否則安裝會失敗。";

    static final String PHONE_SAFETY_TITLE = "安全與隱私";
    static final String PHONE_SAFETY_BODY =
            "• 只有 INTERNET 權限；沒有 Firebase、Realm、推播、廣告 ID、定位或電話權限。\n"
                    + "• 影片只在車機回報「可看影片」時播放；沒有資料時不播放。\n"
                    + "• 只允許 YouTube 網域，其他網址一律阻擋。\n"
                    + "• 請只在停車時使用。Google 官方的 Android Auto 目前不開放第三方影片 App，"
                    + "本 App 屬非官方作法，可能因 Android Auto 更新而失效。";
}
