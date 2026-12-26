package io.github.owo.cartube;

import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.os.Build;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import com.google.android.apps.auto.sdk.CarActivity;
import com.google.android.apps.auto.sdk.CarToast;
import com.google.android.apps.auto.sdk.StatusBarController;

/**
 * 車機端畫面（投影到 Android Auto 的 Activity）。
 *
 * 畫面由下到上：WebView → 全螢幕影片層 → ☰ 按鈕與工具列。
 * 不使用車機感測器檢查、不使用 Fragment、不使用 Support Library。
 */
public class CarTubeActivity extends CarActivity {

    private static final String TAG = "CarTube";
    private static final long BAR_AUTO_HIDE_MS = 6000L;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    // ---- 介面元件 ----
    private FrameLayout root;
    private WebView webView;
    private FrameLayout fullscreenHost;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private Button menuButton;
    private ScrollView barScroll;
    private LinearLayout bar;
    private Button uaButton;

    // ---- 狀態 ----
    private Handler uiHandler;
    private SharedPreferences prefs;
    private boolean pageRequested;
    private boolean desktopUa;
    private GestureDetector tvSwipeDetector;

    private final Runnable hideBar = new Runnable() {
        @Override
        public void run() {
            if (barScroll != null) barScroll.setVisibility(View.GONE);
        }
    };

    // =====================================================================
    // 生命週期
    // =====================================================================

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setIgnoreConfigChanges(ActivityInfo.CONFIG_UI_MODE);   // 日夜模式切換時不要重建 Activity
        uiHandler = new Handler(Looper.getMainLooper());
        prefs = getSharedPreferences(WebConfig.PREFS, MODE_PRIVATE);
        desktopUa = prefs.getBoolean(WebConfig.KEY_DESKTOP_UA, false);

        Window window = getWindow();
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }
            View decor = window.getDecorView();
            if (decor != null) {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
            }
        }

        buildUi();
        setContentView(root);

        // 確保根容器與 WebView 不套用系統邊距（不裁切影片，只移除左右保留黑邊）
        root.setFitsSystemWindows(false);
        root.setPadding(0, 0, 0, 0);
        if (webView != null) {
            webView.setFitsSystemWindows(false);
            webView.setPadding(0, 0, 0, 0);
        }

        StatusBarController statusBar = getCarUiController().getStatusBarController();
        statusBar.hideAppHeader();
        statusBar.hideConnectivityLevel();

        ensureLoaded();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (webView != null) {
            webView.onResume();
            ensureLoaded();
            webView.requestFocus();
        }
    }

    @Override
    public void onStop() {
        uiHandler.removeCallbacksAndMessages(null);
        if (bar != null) {
            if (barScroll != null) barScroll.setVisibility(View.GONE);
        }
        // 移除 webView.onPause()，避免車機切換倒車顯影（R 檔）時中斷背景音訊與影片播放
        super.onStop();
    }

    @Override
    public void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        exitFullscreen();
        if (webView != null) {
            root.removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            exitFullscreen();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /** 旋鈕／方向鍵轉給 WebView（YouTube TV 介面以方向鍵操作）；返回鍵交給系統。 */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (forwardKeyToWebView(keyCode, event)) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (forwardKeyToWebView(keyCode, event)) {
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private boolean forwardKeyToWebView(int keyCode, KeyEvent event) {
        if (webView == null || keyCode == KeyEvent.KEYCODE_BACK) {
            return false;
        }
        return webView.dispatchKeyEvent(event);
    }

    // =====================================================================
    // 建立畫面
    // =====================================================================

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        WebConfig.apply(webView, desktopUa);
        webView.setWebViewClient(new GuardedWebViewClient(blockListener));
        webView.setWebChromeClient(new VideoChromeClient(chromeHost, blockListener));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        setupTvSwipeToDpad(webView);
        root.addView(webView, new FrameLayout.LayoutParams(MATCH, MATCH));

        fullscreenHost = new FrameLayout(this);
        fullscreenHost.setBackgroundColor(Color.BLACK);
        fullscreenHost.setVisibility(View.GONE);
        root.addView(fullscreenHost, new FrameLayout.LayoutParams(MATCH, MATCH));

        buildBar();
    }

    private void buildBar() {
        menuButton = makeButton(Texts.MENU_BUTTON);
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.TOP | Gravity.END);
        menuParams.setMargins(dp(8), dp(8), dp(8), dp(8));
        menuButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleBar();
            }
        });
        root.addView(menuButton, menuParams);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));

        addBarButton("瀏覽器模式", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(WebConfig.URL_WEB);
            }
        });
        addBarButton("電視模式", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(WebConfig.URL_WEB);
            }
        });
        addBarButton(Texts.BAR_RELOAD, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webView.reload();
                scheduleBarHide();
            }
        });
        addBarButton("返回", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
                scheduleBarHide();
            }
        });
        uaButton = addBarButton(desktopUa ? "電腦 UI" : "手機 UI", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                desktopUa = !desktopUa;
                prefs.edit().putBoolean(WebConfig.KEY_DESKTOP_UA, desktopUa).apply();
                uaButton.setText(desktopUa ? "電腦 UI" : "手機 UI");
                // TV 版正在使用電視型態 UA：只記住選擇，不重設 UA、不重新載入（否則會被導回 youtube.com）
                if (!WebConfig.isTvUserAgent(webView)) {
                    WebConfig.setUserAgentMode(webView, desktopUa);
                    webView.reload();
                }
                scheduleBarHide();
            }
        });
        addBarButton("隱藏選單", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (barScroll != null) barScroll.setVisibility(View.GONE);
                menuButton.setAlpha(0.0f);
                uiHandler.removeCallbacks(hideBar);
                Toast.makeText(CarTubeActivity.this, "已隱藏 ☰，再點右上角即可恢復", Toast.LENGTH_SHORT).show();
            }
        });

        barScroll = new ScrollView(this);
        barScroll.setBackground(roundedBackground(0xE6202830, dp(14)));
        barScroll.setVisibility(View.GONE);
        barScroll.addView(bar, new ViewGroup.LayoutParams(WRAP, WRAP));
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        barParams.setMargins(dp(8), dp(64), dp(8), dp(8));
        root.addView(barScroll, barParams);
    }

    private Button addBarButton(String text, View.OnClickListener onClick) {
        Button button = makeButton(text);
        button.setOnClickListener(onClick);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, dp(40));
        params.setMargins(0, dp(2), 0, dp(2));
        bar.addView(button, params);
        return button;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setBackground(roundedBackground(0xCC2B3642, dp(10)));
        button.setMinWidth(dp(48));
        button.setMinHeight(dp(40));
        button.setPadding(dp(10), 0, dp(10), 0);
        return button;
    }

    private GradientDrawable roundedBackground(int color, int radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radiusPx);
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    // =====================================================================
    // 工具列與載入
    // =====================================================================

    private void toggleBar() {
        if (menuButton.getAlpha() < 1.0f) {
            menuButton.setAlpha(1.0f);
        }
        if (barScroll.getVisibility() == View.VISIBLE) {
            if (barScroll != null) barScroll.setVisibility(View.GONE);
            uiHandler.removeCallbacks(hideBar);
        } else {
            barScroll.setVisibility(View.VISIBLE);
            scheduleBarHide();
        }
    }

    private void scheduleBarHide() {
        uiHandler.removeCallbacks(hideBar);
        uiHandler.postDelayed(hideBar, BAR_AUTO_HIDE_MS);
    }

    private void ensureLoaded() {
        if (webView != null && !pageRequested) {
            load(WebConfig.URL_TV);
        }
    }

    private void load(String url) {
        pageRequested = true;
        WebConfig.loadUrl(webView, url, desktopUa);
        scheduleBarHide();
    }

    // =====================================================================
    // WebView 回呼
    // =====================================================================

    private final GuardedWebViewClient.Listener blockListener = new GuardedWebViewClient.Listener() {
        @Override
        public void onBlocked(UrlPolicy.Verdict verdict, String url) {
            Log.i(TAG, "blocked navigation: " + verdict);   // 不記錄完整網址，避免把瀏覽內容寫進 log
            String host = "";
            try {
                java.net.URI u = new java.net.URI(url);
                host = (u.getHost() != null ? u.getHost() : u.getScheme());
            } catch (Exception ignored) {
            }
            String message = (verdict == UrlPolicy.Verdict.BLOCK_SIGN_IN ? Texts.TOAST_SIGN_IN : Texts.TOAST_BLOCKED)
                    + (host != null && !host.isEmpty() ? " (" + host + ")" : "");
            CarToast.makeText(CarTubeActivity.this, message, Toast.LENGTH_LONG).show();
            Toast.makeText(CarTubeActivity.this, message, Toast.LENGTH_LONG).show();
        }

        @Override
        public void onRendererGone() {
            Log.w(TAG, "WebView renderer gone; rebuilding");
            uiHandler.post(new Runnable() {
                @Override
                public void run() {
                    rebuildWebView();
                }
            });
        }
    };

    private final VideoChromeClient.Host chromeHost = new VideoChromeClient.Host() {
        @Override
        public void onEnterFullscreen(View view, WebChromeClient.CustomViewCallback callback) {
            exitFullscreen();
            customView = view;
            customViewCallback = callback;
            fullscreenHost.addView(view, new FrameLayout.LayoutParams(MATCH, MATCH));
            fullscreenHost.setVisibility(View.VISIBLE);
        }

        @Override
        public void onExitFullscreen() {
            exitFullscreen();
        }
    };

    private void exitFullscreen() {
        if (customView == null) {
            return;
        }
        fullscreenHost.removeView(customView);
        fullscreenHost.setVisibility(View.GONE);
        customView = null;
        WebChromeClient.CustomViewCallback callback = customViewCallback;
        customViewCallback = null;
        if (callback != null) {
            callback.onCustomViewHidden();
        }
    }

    /** 網頁程序被系統回收後，重新建立 WebView（登入資料在磁碟上，不會遺失）。 */
    private void rebuildWebView() {
        if (webView == null) {
            return;
        }
        exitFullscreen();
        root.removeView(webView);
        webView.destroy();
        webView = new WebView(this);
        WebConfig.apply(webView, desktopUa);
        webView.setWebViewClient(new GuardedWebViewClient(blockListener));
        webView.setWebChromeClient(new VideoChromeClient(chromeHost, blockListener));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        setupTvSwipeToDpad(webView);
        root.addView(webView, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        CarToast.makeText(this, Texts.TOAST_RENDERER, Toast.LENGTH_SHORT).show();
        pageRequested = false;
        ensureLoaded();
        webView.requestFocus();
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
