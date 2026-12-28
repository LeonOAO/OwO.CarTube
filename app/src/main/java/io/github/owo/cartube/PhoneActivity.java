package io.github.owo.cartube;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 手機端畫面：登入 YouTube（電視代碼）、清除登入資料。
 *
 * 這裡的 WebView 與車機端的 WebView 屬於同一個 App，所以共用同一份 Cookie 與網站儲存；
 * 在手機完成電視代碼登入後，車機端就是已登入狀態。
 * Google 帳號密碼一律在手機的瀏覽器輸入，本 App 不經手。
 *
 * 外觀沿用 OwO 購物小幫手的「奶油蛋糕」面板風格：
 *   奶油漸層底 → 蛋糕面板（草莓糖霜）→ 表情徽章標題 → 奶油說明框 → 圓角膠囊按鈕。
 * 所有文字仍集中在 {@link Texts}；表情符號只是獨立的裝飾 TextView，不改動任何既有文字。
 */
public class PhoneActivity extends Activity {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    // ---- 裝飾用表情（以 Unicode 跳脫表示，避免檔案編碼影響）----
    private static final String EMOJI_STRAWBERRY = "\uD83C\uDF53"; // 🍓
    private static final String EMOJI_CAKE = "\uD83C\uDF70";       // 🍰
    private static final String EMOJI_LOCK = "\uD83D\uDD12";       // 🔒
    private static final String EMOJI_CUPCAKE = "\uD83E\uDDC1";    // 🧁
    private static final String EMOJI_COOKIE = "\uD83C\uDF6A";     // 🍪
    private static final String EMOJI_CHOCOLATE = "\uD83C\uDF6B";  // 🍫

    private static final long REDIRECT_HOME_DELAY_MS = 10_000L;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable redirectHomeRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && !isDestroyed() && webView != null && webView.getVisibility() == View.VISIBLE) {
                loadInPhone("https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Dzh-TW%26next%3Dhttps%253A%252F%252Fwww.youtube.com%252F&hl=zh-TW&ec=65620");
            }
        }
    };

    private WebView webView;
    private FrameLayout webFrame;
    private boolean desktopUa = false;
    private GestureDetector tvSwipeDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        desktopUa = getSharedPreferences(WebConfig.PREFS, MODE_PRIVATE)
                .getBoolean(WebConfig.KEY_DESKTOP_UA, false);

        // 背景由主題的 windowBackground（奶油漸層）提供，這裡不再塗色
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(18), dp(18), dp(18), dp(28));
        scroll.addView(column, new ViewGroup.LayoutParams(MATCH, WRAP));

        // ---- 標題列：圖示 + App 名稱 ----
        column.addView(buildHeader());

        // ---- 登入 ----
        LinearLayout login = panel();
        login.addView(titleRow(EMOJI_STRAWBERRY, Texts.PHONE_LOGIN_TITLE, EMOJI_CAKE));
        login.addView(noteBox(Texts.PHONE_LOGIN_BODY), params(MATCH, WRAP, 12));

        login.addView(pill(Texts.PHONE_BTN_LOAD_TV, R.drawable.btn_primary, 0xFFFFFFFF,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        loadInPhone(WebConfig.URL_TV);
                    }
                }), params(MATCH, dp(52), 14));

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        Button activate = pill(Texts.PHONE_BTN_ACTIVATE, R.drawable.btn_secondary,
                getColor(R.color.primary_dark), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openInBrowser(WebConfig.URL_ACTIVATE);
                    }
                });
        Button reload = pill(Texts.PHONE_BTN_RELOAD, R.drawable.btn_secondary,
                getColor(R.color.primary_dark), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (webView.getUrl() == null) {
                            loadInPhone(WebConfig.URL_TV);
                        } else {
                            webView.reload();
                        }
                    }
                });
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(52), 1f);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, dp(52), 1f);
        right.setMarginStart(dp(8));
        buttonRow.addView(activate, left);
        buttonRow.addView(reload, right);
        login.addView(buttonRow, params(MATCH, WRAP, 8));

        // 手機端的 WebView：放在擠花奶油邊的框內，載入前整個隱藏
        webFrame = new FrameLayout(this);
        webFrame.setBackgroundResource(R.drawable.step_panel);
        webFrame.setVisibility(View.GONE);
        webView = createWebView();
        webView.setVisibility(View.GONE);
        webFrame.addView(webView, new FrameLayout.LayoutParams(MATCH, dp(420)));
        login.addView(webFrame, params(MATCH, WRAP, 12));
        column.addView(login, params(MATCH, WRAP, 14));

        // ---- 網頁版測試 ----
        LinearLayout testPanel = panel();
        testPanel.addView(titleRow(EMOJI_COOKIE, Texts.PHONE_TEST_TITLE, EMOJI_CHOCOLATE));

        LinearLayout testRow = new LinearLayout(this);
        testRow.setOrientation(LinearLayout.HORIZONTAL);
        Button openWebBtn = pill(Texts.PHONE_BTN_OPEN_WEB, R.drawable.btn_secondary,
                getColor(R.color.primary_dark), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        loadInPhone(WebConfig.URL_WEB);
                    }
                });
        final Button modeBtn = pill(desktopUa ? Texts.PHONE_MODE_DESKTOP : Texts.PHONE_MODE_MOBILE,
                R.drawable.btn_secondary, getColor(R.color.primary_dark), null);
        modeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                desktopUa = !desktopUa;
                getSharedPreferences(WebConfig.PREFS, MODE_PRIVATE)
                        .edit().putBoolean(WebConfig.KEY_DESKTOP_UA, desktopUa).apply();
                modeBtn.setText(desktopUa ? Texts.PHONE_MODE_DESKTOP : Texts.PHONE_MODE_MOBILE);
                if (webView.getVisibility() == View.VISIBLE && !WebConfig.isTvUserAgent(webView)) {
                    WebConfig.setUserAgentMode(webView, desktopUa);
                    webView.reload();
                }
            }
        });
        LinearLayout.LayoutParams tLeft = new LinearLayout.LayoutParams(0, dp(52), 1f);
        LinearLayout.LayoutParams tRight = new LinearLayout.LayoutParams(0, dp(52), 1f);
        tRight.setMarginStart(dp(8));
        testRow.addView(openWebBtn, tLeft);
        testRow.addView(modeBtn, tRight);
        testPanel.addView(testRow, params(MATCH, WRAP, 12));
        column.addView(testPanel, params(MATCH, WRAP, 14));

        // ---- 登出 ----
        column.addView(pill(Texts.PHONE_BTN_LOGOUT, R.drawable.btn_danger, getColor(R.color.danger),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        WebConfig.clearLoginData(webView);
                        toast(Texts.PHONE_LOGOUT_DONE);
                    }
                }), params(MATCH, dp(52), 14));

        // ---- 免責聲明 ----
        LinearLayout safety = panel();
        safety.addView(titleRow(EMOJI_LOCK, Texts.PHONE_SAFETY_TITLE, EMOJI_CUPCAKE));
        safety.addView(noteBox(Texts.PHONE_SAFETY_BODY), params(MATCH, WRAP, 12));
        column.addView(safety, params(MATCH, WRAP, 14));

        setContentView(scroll);
    }

    @Override
    protected void onPause() {
        webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(redirectHomeRunnable);
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) {
                parent.removeView(webView);
            }
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView.getVisibility() == View.VISIBLE && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    // ---------------------------------------------------------------------
    // WebView
    // ---------------------------------------------------------------------

    private WebView createWebView() {
        final WebView view = new WebView(this);
        WebConfig.apply(view, desktopUa);
        roundCorners(view, dp(14));
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        setupTvSwipeToDpad(view);
        view.setWebViewClient(new GuardedWebViewClient(new GuardedWebViewClient.Listener() {
            @Override
            public void onBlocked(UrlPolicy.Verdict verdict, String url) {
                final String reason = (verdict == UrlPolicy.Verdict.BLOCK_SIGN_IN
                        ? Texts.TOAST_SIGN_IN : Texts.TOAST_BLOCKED);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (webView != null && webView.getVisibility() == View.VISIBLE) {
                            uiHandler.removeCallbacks(redirectHomeRunnable);
                            toast(reason);
                            uiHandler.postDelayed(redirectHomeRunnable, REDIRECT_HOME_DELAY_MS);
                        } else {
                            toast(reason);
                        }
                    }
                });
            }

            @Override
            public void onRendererGone() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        rebuildWebView(view);
                    }
                });
            }
        }));
        return view;
    }

    /** 網頁程序被系統回收後重建 WebView（保留原本位置、高度與顯示狀態）。 */
    private void rebuildWebView(WebView crashed) {
        if (isFinishing() || isDestroyed() || webView == null || crashed != webView) {
            return;
        }
        ViewGroup parent = (ViewGroup) webView.getParent();
        if (parent == null) {
            return;
        }
        int index = parent.indexOfChild(webView);
        ViewGroup.LayoutParams params = webView.getLayoutParams();
        int visibility = webView.getVisibility();

        parent.removeView(webView);
        webView.destroy();

        webView = createWebView();
        webView.setVisibility(visibility);
        parent.addView(webView, index, params);
        toast(Texts.TOAST_RENDERER);
    }

    private void loadInPhone(String url) {
        uiHandler.removeCallbacks(redirectHomeRunnable);
        webFrame.setVisibility(View.VISIBLE);
        webView.setVisibility(View.VISIBLE);
        WebConfig.loadUrl(webView, url, desktopUa);
    }

    private void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast(Texts.PHONE_NO_BROWSER);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    // ---------------------------------------------------------------------
    // 畫面元件（奶油蛋糕風格）
    // ---------------------------------------------------------------------

    /** 最上方：App 圖示 + 名稱。 */
    private LinearLayout buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setContentDescription(Texts.APP_NAME);
        header.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

        TextView name = text(Texts.APP_NAME, 28, getColor(R.color.primary_dark), true);
        name.setMaxLines(1);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        nameParams.setMarginStart(dp(12));
        header.addView(name, nameParams);
        return header;
    }

    /**
     * 蛋糕面板：底部巧克力陰影、奶油本體、頂部草莓糖霜與糖霜滴落。
     * 內距由背景圖本身提供，所以這裡先設定背景、不要再手動 setPadding。
     */
    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.panel);
        return panel;
    }

    /** 標題列：左側表情徽章（奶油小圓盤）+ 標題文字 + 右側小表情。 */
    private LinearLayout titleRow(String badgeEmoji, String title, String tailEmoji) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(this);
        badge.setText(badgeEmoji);
        badge.setTextSize(16);
        badge.setGravity(Gravity.CENTER);
        badge.setIncludeFontPadding(false);
        badge.setBackgroundResource(R.drawable.emoji_badge);
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(32), dp(32));
        badgeParams.setMarginEnd(dp(8));
        row.addView(badge, badgeParams);

        // 標題允許換行（較長的標題在窄螢幕上會折成兩行，不會被截斷）
        TextView titleView = text(title, 17, getColor(R.color.primary_dark), true);
        row.addView(titleView, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView tail = new TextView(this);
        tail.setText(tailEmoji);
        tail.setTextSize(14);
        tail.setIncludeFontPadding(false);
        tail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tailParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        tailParams.setMarginStart(dp(6));
        row.addView(tail, tailParams);
        return row;
    }

    /**
     * 奶油說明框（虛線焦糖邊）：把多行說明依「換行」逐行顯示。
     * 只是排版：每一行的文字與原本完全相同，沒有增刪或改寫。
     */
    private LinearLayout noteBox(String body) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.status_panel);
        String[] lines = body.split("\n");
        boolean first = true;
        for (String line : lines) {
            if (line.trim().isEmpty()) {
                continue;
            }
            TextView view = text(line, 14, getColor(R.color.text_primary), false);
            view.setLineSpacing(dp(3), 1f);
            box.addView(view, params(MATCH, WRAP, first ? 0 : 8));
            first = false;
        }
        return box;
    }

    /** 圓角膠囊按鈕（高 52dp、圓角 26dp），三種樣式由背景圖與文字色決定。 */
    private Button pill(String label, int backgroundRes, int textColor, View.OnClickListener onClick) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(textColor);
        button.setTextSize(15);
        button.setTypeface(button.getTypeface(), Typeface.BOLD);
        button.setBackgroundResource(backgroundRes);
        button.setStateListAnimator(null);     // 去掉系統按鈕的陰影抬起動畫，維持扁平的奶油質感
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setOnClickListener(onClick);
        return button;
    }

    /** 讓 View 的內容被裁成圓角（WebView 放進圓角框時用）。 */
    private void roundCorners(View view, final int radiusPx) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
            }
        });
        view.setClipToOutline(true);
    }

    // ---------------------------------------------------------------------
    // 小工具
    // ---------------------------------------------------------------------

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(view.getTypeface(), Typeface.BOLD);
        }
        return view;
    }

    /** 寬、高（像素或 MATCH/WRAP）與上方間距（dp）。 */
    private LinearLayout.LayoutParams params(int width, int height, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = dp(topDp);
        return params;
    }

    /** TV 版不支援觸控捲動：將手指滑動轉譯為 D-pad 方向鍵事件，點擊事件仍交由 WebView 處理。 */
    private void setupTvSwipeToDpad(final WebView target) {
        final int minDistancePx = dp(48);   // 超過 48dp 才算滑動，避免誤觸點擊
        final int minVelocityPx = dp(80);   // 避免極慢速拖曳誤判

        tvSwipeDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return false;   // 回傳 false 讓一般點擊事件繼續傳給 WebView
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null || !WebConfig.isTvUserAgent(target)) {
                    return false;
                }
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();

                if (Math.abs(dx) > Math.abs(dy)) {
                    if (Math.abs(dx) > minDistancePx && Math.abs(velocityX) > minVelocityPx) {
                        // 手指往左滑 -> 右移焦點；往右滑 -> 左移焦點
                        dispatchDpadKey(target, dx < 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
                        return true;
                    }
                } else {
                    if (Math.abs(dy) > minDistancePx && Math.abs(velocityY) > minVelocityPx) {
                        // 手指往上滑 -> 下移焦點；往下滑 -> 上移焦點
                        dispatchDpadKey(target, dy < 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
                        return true;
                    }
                }
                return false;
            }
        });

        target.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (WebConfig.isTvUserAgent(target) && tvSwipeDetector != null) {
                    tvSwipeDetector.onTouchEvent(event);
                }
                // 一律回傳 false，確保點擊影片、暫停／播放等觸控操作正常運作
                return false;
            }
        });
    }

    private void dispatchDpadKey(WebView target, int keyCode) {
        target.requestFocus();
        target.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        target.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
    }
}
