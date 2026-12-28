package io.github.owo.cartube;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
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
 * 畫面由下到上：WebView → 全螢幕影片層 → 可拖曳 ☰ 按鈕與工具列。
 * 不使用車機感測器檢查、不使用 Fragment、不使用 Support Library。
 */
public class CarTubeActivity extends CarActivity {

    private static final String TAG = "CarTube";
    private static final long BAR_AUTO_HIDE_MS = 6000L;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final String KEY_MENU_X = "menu_btn_x";
    private static final String KEY_MENU_Y = "menu_btn_y";
    private static final String KEY_VIDEO_COVER = "video_cover_enabled";

    /** 保留原本 YouTube 電視模式去左右黑邊的滿版樣式，並加上 documentElement 備援。 */
    private static final String JS_ENABLE_COVER =
            "(() => {"
            + "let s = document.getElementById('owo-cover-style');"
            + "if (!s) {"
            + "  s = document.createElement('style');"
            + "  s.id = 'owo-cover-style';"
            + "  const parent = document.head || document.documentElement;"
            + "  if (parent) parent.appendChild(s);"
            + "}"
            + "s.textContent = 'video, .html5-video-player, .html5-video-container {"
            + "width: 100vw !important; height: 100vh !important; left: 0 !important; top: 0 !important; object-fit: cover !important; }';"
            + "})();";

    private static final String JS_DISABLE_COVER =
            "(() => { const el = document.getElementById('owo-cover-style'); if (el) el.remove(); })();";

    /** 防止倒車或畫面被遮蔽時，YouTube 網頁因偵測到 document.hidden 而自動暫停播放。 */
    private static final String JS_KEEP_ALIVE_VISIBLE =
            "(() => {"
            + "if (window.__owoKeepAlive) return;"
            + "window.__owoKeepAlive = true;"
            + "try {"
            + "Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });"
            + "Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });"
            + "document.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);"
            + "document.addEventListener('webkitvisibilitychange', e => e.stopImmediatePropagation(), true);"
            + "} catch (e) {}"
            + "})();";

    // ---- 介面元件 ----
    private FrameLayout root;
    private BackgroundWebView webView;
    private BackgroundFrameLayout fullscreenHost;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private Button menuButton;
    private ScrollView barScroll;
    private LinearLayout bar;
    private Button uaButton;
    private Button coverButton;

    // ---- 狀態 ----
    private Handler uiHandler;
    private SharedPreferences prefs;
    private boolean pageRequested;
    private boolean desktopUa;
    private boolean videoCover;
    private boolean menuHidden;
    private boolean savedMenuApplied;
    private String lastLoadedUrl = WebConfig.URL_WEB;
    private GestureDetector tvSwipeDetector;

    private final Runnable hideBar = new Runnable() {
        @Override
        public void run() {
            if (barScroll != null) {
                barScroll.setVisibility(View.GONE);
            }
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
        videoCover = prefs.getBoolean(KEY_VIDEO_COVER, false);

        buildUi();
        setContentView(root);

        // 確保根容器與 WebView 不套用系統邊距
        root.setFitsSystemWindows(false);
        root.setPadding(0, 0, 0, 0);
        if (webView != null) {
            webView.setFitsSystemWindows(false);
            webView.setPadding(0, 0, 0, 0);
        }

        StatusBarController statusBar = getCarUiController().getStatusBarController();
        statusBar.hideAppHeader();
        statusBar.hideConnectivityLevel();

        Intent serviceIntent = new Intent(this, KeepAliveMediaService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "KeepAliveMediaService start skipped: " + e.getClass().getSimpleName());
        }

        ensureLoaded();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (webView != null) {
            webView.onResume();
            ensureLoaded();
            applyVideoCoverState();
            applyKeepAliveScript();
            webView.requestFocus();
        }
    }

    @Override
    public void onStop() {
        if (uiHandler != null) {
            uiHandler.removeCallbacks(hideBar);
        }
        if (barScroll != null) {
            barScroll.setVisibility(View.GONE);
        }
        // 移除 webView.onPause()，避免車機切換倒車顯影（R 檔）時中斷背景音訊與影片播放
        super.onStop();
    }

    @Override
    public void onDestroy() {
        try {
            stopService(new Intent(this, KeepAliveMediaService.class));
        } catch (RuntimeException ignored) {
        }
        if (uiHandler != null) {
            uiHandler.removeCallbacksAndMessages(null);
        }
        exitFullscreen();
        if (webView != null) {
            webView.setAllowHide(true);
            if (root != null) {
                root.removeView(webView);
            }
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

    /** 旋鈕／方向鍵轉給 WebView（YouTube TV 介面以方向鍵操作）；返回鍵與音量／語音鍵交給系統。 */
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
        if (webView == null
                || keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
                || keyCode == KeyEvent.KEYCODE_VOICE_ASSIST
                || keyCode == KeyEvent.KEYCODE_ASSIST) {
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

        webView = createBackgroundWebView();
        root.addView(webView, new FrameLayout.LayoutParams(MATCH, MATCH));

        fullscreenHost = new BackgroundFrameLayout(this);
        fullscreenHost.setBackgroundColor(Color.BLACK);
        fullscreenHost.setVisibility(View.GONE);
        root.addView(fullscreenHost, new FrameLayout.LayoutParams(MATCH, MATCH));

        buildBar();
        setupRootLayoutClamp();
    }

    private BackgroundWebView createBackgroundWebView() {
        BackgroundWebView view = new BackgroundWebView(this);
        WebConfig.apply(view, desktopUa);
        view.setWebViewClient(new GuardedWebViewClient(blockListener));
        view.setWebChromeClient(new VideoChromeClient(chromeHost, blockListener));
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        view.setFitsSystemWindows(false);
        view.setPadding(0, 0, 0, 0);
        setupTvSwipeToDpad(view);
        return view;
    }

    /** 監聽視窗尺寸變化（例如 Coolwalk 分割視窗縮放），確保 ☰ 與選單不會跑到畫面外。 */
    private void setupRootLayoutClamp() {
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(
                    View v, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (root == null || menuButton == null) {
                    return;
                }
                int width = right - left;
                int height = bottom - top;
                int oldWidth = oldRight - oldLeft;
                int oldHeight = oldBottom - oldTop;
                if (width <= 0 || height <= 0 || menuButton.getWidth() <= 0 || menuButton.getHeight() <= 0) {
                    return;
                }

                if (!savedMenuApplied) {
                    savedMenuApplied = true;
                    if (prefs.contains(KEY_MENU_X) && prefs.contains(KEY_MENU_Y)) {
                        float savedX = prefs.getFloat(KEY_MENU_X, menuButton.getX());
                        float savedY = prefs.getFloat(KEY_MENU_Y, menuButton.getY());
                        menuButton.setX(clampX(savedX));
                        menuButton.setY(clampY(savedY));
                    }
                } else if (width != oldWidth || height != oldHeight) {
                    menuButton.setX(clampX(menuButton.getX()));
                    menuButton.setY(clampY(menuButton.getY()));
                }

                if (barScroll != null && barScroll.getVisibility() == View.VISIBLE) {
                    positionBarNearMenuButton();
                }
            }
        });
    }

    private void buildBar() {
        menuButton = makeButton(Texts.MENU_BUTTON);
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.TOP | Gravity.END);
        menuParams.setMargins(dp(8), dp(8), dp(8), dp(8));
        root.addView(menuButton, menuParams);
        setupDraggableMenuButton();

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
                load(WebConfig.URL_TV);
            }
        });
        coverButton = addBarButton(videoCover ? "影片：滿版" : "影片：原比例", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                videoCover = !videoCover;
                prefs.edit().putBoolean(KEY_VIDEO_COVER, videoCover).apply();
                coverButton.setText(videoCover ? "影片：滿版" : "影片：原比例");
                applyVideoCoverState();
                showCarToast(
                        videoCover ? "已開啟影片滿版（object-fit: cover）" : "已恢復影片原比例",
                        Toast.LENGTH_SHORT
                );
                scheduleBarHide();
            }
        });
        addBarButton(Texts.BAR_RELOAD, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView != null) {
                    webView.reload();
                }
                uiHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        applyKeepAliveScript();
                        if (videoCover) {
                            applyVideoCoverState();
                        }
                    }
                }, 1200L);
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
                if (webView != null && !WebConfig.isTvUserAgent(webView)) {
                    WebConfig.setUserAgentMode(webView, desktopUa);
                    webView.reload();
                }
                scheduleBarHide();
            }
        });
        addBarButton("隱藏選單", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (barScroll != null) {
                    barScroll.setVisibility(View.GONE);
                }
                menuHidden = true;
                if (menuButton != null) {
                    menuButton.setAlpha(0.0f);
                }
                uiHandler.removeCallbacks(hideBar);
                showCarToast("已隱藏 ☰，再點原位置即可恢復", Toast.LENGTH_SHORT);
            }
        });

        barScroll = new ScrollView(this);
        barScroll.setBackground(roundedBackground(0xE6202830, dp(14)));
        barScroll.setVisibility(View.GONE);
        barScroll.addView(bar, new ViewGroup.LayoutParams(WRAP, WRAP));
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.START);
        root.addView(barScroll, barParams);
    }

    /** 注入或移除影片滿版 CSS（object-fit: cover），吃掉左右黑邊。 */
    private void applyVideoCoverState() {
        if (webView == null) {
            return;
        }
        String js = videoCover ? JS_ENABLE_COVER : JS_DISABLE_COVER;
        webView.evaluateJavascript(js, null);
    }

    /** 注入防背景暫停 JS，避免 YouTube 偵測到畫面隱藏時自動 pause。 */
    private void applyKeepAliveScript() {
        if (webView == null) {
            return;
        }
        webView.evaluateJavascript(JS_KEEP_ALIVE_VISIBLE, null);
    }

    /** 在車機螢幕顯示提示（確保於主執行緒執行，失敗時退回系統 Toast）。 */
    private void showCarToast(final String message, final int duration) {
        Runnable task = new Runnable() {
            @Override
            public void run() {
                try {
                    CarToast.makeText(CarTubeActivity.this, message, duration).show();
                } catch (RuntimeException e) {
                    Toast.makeText(CarTubeActivity.this, message, duration).show();
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else if (uiHandler != null) {
            uiHandler.post(task);
        }
    }

    /** 讓 ☰ 按鈕可自由拖曳並記憶位置；隱藏狀態時鎖住拖曳，避免盲點手滑把隱形按鈕拖走。 */
    private void setupDraggableMenuButton() {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        menuButton.setOnTouchListener(new View.OnTouchListener() {
            private float downRawX;
            private float downRawY;
            private float startX;
            private float startY;
            private boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        startX = v.getX();
                        startY = v.getY();
                        dragging = false;
                        return true;

                    case MotionEvent.ACTION_MOVE: {
                        if (menuHidden) {
                            return true;
                        }
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (!dragging && Math.hypot(dx, dy) > touchSlop) {
                            dragging = true;
                            if (barScroll != null && barScroll.getVisibility() == View.VISIBLE) {
                                barScroll.setVisibility(View.GONE);
                                uiHandler.removeCallbacks(hideBar);
                            }
                        }
                        if (dragging) {
                            v.setX(clampX(startX + dx));
                            v.setY(clampY(startY + dy));
                        }
                        return true;
                    }

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging && !menuHidden) {
                            prefs.edit()
                                    .putFloat(KEY_MENU_X, v.getX())
                                    .putFloat(KEY_MENU_Y, v.getY())
                                    .apply();
                        } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                            toggleBar();
                        }
                        dragging = false;
                        return true;

                    default:
                        return false;
                }
            }
        });
    }

    private float clampX(float x) {
        if (root == null || menuButton == null) {
            return Math.max(0f, x);
        }
        int maxX = Math.max(0, root.getWidth() - menuButton.getWidth());
        return Math.max(0f, Math.min(x, maxX));
    }

    private float clampY(float y) {
        if (root == null || menuButton == null) {
            return Math.max(0f, y);
        }
        int maxY = Math.max(0, root.getHeight() - menuButton.getHeight());
        return Math.max(0f, Math.min(y, maxY));
    }

    /** 依 ☰ 當下位置自動將展開選單貼齊安全方向（避免超出螢幕）。 */
    private void positionBarNearMenuButton() {
        if (root == null || menuButton == null || barScroll == null) {
            return;
        }
        barScroll.post(new Runnable() {
            @Override
            public void run() {
                if (root == null || menuButton == null || barScroll == null) {
                    return;
                }
                int rootW = root.getWidth();
                int rootH = root.getHeight();
                if (rootW <= 0 || rootH <= 0) {
                    return;
                }
                int barW = barScroll.getWidth();
                int barH = barScroll.getHeight();
                int gap = dp(6);

                float btnX = menuButton.getX();
                float btnY = menuButton.getY();
                int btnW = menuButton.getWidth();
                int btnH = menuButton.getHeight();

                float targetX;
                if (btnX + btnW / 2f > rootW / 2f) {
                    // 按鈕在右半邊：選單右緣對齊按鈕右緣
                    targetX = btnX + btnW - barW;
                } else {
                    // 按鈕在左半邊：選單左緣對齊按鈕左緣
                    targetX = btnX;
                }

                float targetY;
                if (btnY + btnH + gap + barH <= rootH) {
                    // 下方空間夠：往下方展開
                    targetY = btnY + btnH + gap;
                } else {
                    // 下方空間不夠：改往上方展開
                    targetY = btnY - barH - gap;
                }

                float maxX = Math.max(0f, rootW - barW);
                float maxY = Math.max(0f, rootH - barH);
                barScroll.setX(Math.max(0f, Math.min(targetX, maxX)));
                barScroll.setY(Math.max(0f, Math.min(targetY, maxY)));
            }
        });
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
        if (menuButton == null || barScroll == null) {
            return;
        }
        if (menuHidden || menuButton.getAlpha() < 1.0f) {
            menuHidden = false;
            menuButton.setAlpha(1.0f);
        }
        if (barScroll.getVisibility() == View.VISIBLE) {
            barScroll.setVisibility(View.GONE);
            uiHandler.removeCallbacks(hideBar);
        } else {
            barScroll.setVisibility(View.VISIBLE);
            positionBarNearMenuButton();
            scheduleBarHide();
        }
    }

    private void scheduleBarHide() {
        uiHandler.removeCallbacks(hideBar);
        uiHandler.postDelayed(hideBar, BAR_AUTO_HIDE_MS);
    }

    private void ensureLoaded() {
        if (webView != null && !pageRequested) {
            load(lastLoadedUrl != null ? lastLoadedUrl : WebConfig.URL_WEB);
        }
    }

    private void load(String url) {
        if (webView == null) {
            return;
        }
        lastLoadedUrl = url;
        pageRequested = true;
        WebConfig.loadUrl(webView, url, desktopUa);
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                applyKeepAliveScript();
                if (videoCover) {
                    applyVideoCoverState();
                }
            }
        }, 1500L);
        scheduleBarHide();
    }

    // =====================================================================
    // WebView 回呼
    // =====================================================================

    private final GuardedWebViewClient.Listener blockListener = new GuardedWebViewClient.Listener() {
        @Override
        public void onBlocked(final UrlPolicy.Verdict verdict, final String url) {
            Log.i(TAG, "blocked navigation: " + verdict);   // 不記錄完整網址，避免把瀏覽內容寫進 log
            String host = "";
            try {
                java.net.URI u = new java.net.URI(url);
                host = (u.getHost() != null ? u.getHost() : u.getScheme());
            } catch (Exception ignored) {
            }
            final String message = (verdict == UrlPolicy.Verdict.BLOCK_SIGN_IN ? Texts.TOAST_SIGN_IN : Texts.TOAST_BLOCKED)
                    + (host != null && !host.isEmpty() ? " (" + host + ")" : "");
            showCarToast(message, Toast.LENGTH_LONG);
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

        @Override
        public void onPageFinished(final String url) {
            uiHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (webView == null) {
                        return;
                    }
                    if (url != null
                            && !"about:blank".equals(url)
                            && UrlPolicy.check(url) == UrlPolicy.Verdict.ALLOW) {
                        lastLoadedUrl = url;
                    }
                    applyKeepAliveScript();
                    if (videoCover) {
                        applyVideoCoverState();
                    }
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
            fullscreenHost.setKeepVisible(true);
            fullscreenHost.addView(view, new FrameLayout.LayoutParams(MATCH, MATCH));
            fullscreenHost.setVisibility(View.VISIBLE);
            applyVideoCoverState();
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
        fullscreenHost.setKeepVisible(false);
        fullscreenHost.removeView(customView);
        fullscreenHost.setVisibility(View.GONE);
        customView = null;
        WebChromeClient.CustomViewCallback callback = customViewCallback;
        customViewCallback = null;
        if (callback != null) {
            callback.onCustomViewHidden();
        }
    }

    /** 網頁程序被系統回收後，重新建立 WebView 並保留原本模式／網址與無邊距設定。 */
    private void rebuildWebView() {
        if (webView == null || root == null) {
            return;
        }
        boolean wasTv = WebConfig.isTvUserAgent(webView);
        String currentUrl = webView.getUrl();
        String targetUrl = (currentUrl != null && !currentUrl.isEmpty() && !"about:blank".equals(currentUrl))
                ? currentUrl
                : lastLoadedUrl;
        if (targetUrl == null || UrlPolicy.check(targetUrl) != UrlPolicy.Verdict.ALLOW) {
            targetUrl = wasTv ? WebConfig.URL_TV : WebConfig.URL_WEB;
        } else if (wasTv && !WebConfig.isTvUrl(targetUrl)) {
            targetUrl = WebConfig.URL_TV;
        }

        exitFullscreen();
        webView.setAllowHide(true);
        root.removeView(webView);
        webView.destroy();

        webView = createBackgroundWebView();
        root.addView(webView, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        showCarToast(Texts.TOAST_RENDERER, Toast.LENGTH_SHORT);
        pageRequested = false;
        load(targetUrl);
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

    // =====================================================================
    // 背景保活 WebView（避免切主頁／地圖／環景時被 Chromium 判定隱藏而暫停）
    // =====================================================================

    private static final class BackgroundWebView extends WebView {
        private boolean allowHide;

        BackgroundWebView(Context context) {
            super(context);
        }

        void setAllowHide(boolean allowHide) {
            this.allowHide = allowHide;
        }

        @Override
        public void dispatchWindowVisibilityChanged(int visibility) {
            if (!allowHide && visibility != View.VISIBLE) {
                super.dispatchWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.dispatchWindowVisibilityChanged(visibility);
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            if (!allowHide && visibility != View.VISIBLE) {
                super.onWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.onWindowVisibilityChanged(visibility);
        }

        @Override
        protected void dispatchVisibilityChanged(View changedView, int visibility) {
            if (!allowHide && visibility != View.VISIBLE) {
                super.dispatchVisibilityChanged(changedView, View.VISIBLE);
                return;
            }
            super.dispatchVisibilityChanged(changedView, visibility);
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            if (!allowHide && visibility != View.VISIBLE) {
                super.onVisibilityChanged(changedView, View.VISIBLE);
                return;
            }
            super.onVisibilityChanged(changedView, visibility);
        }

        @Override
        public void onVisibilityAggregated(boolean isVisible) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (!allowHide && !isVisible) {
                    super.onVisibilityAggregated(true);
                    return;
                }
                super.onVisibilityAggregated(isVisible);
            }
        }
    }

    // =====================================================================
    // 背景保活全螢幕容器（避免按 YouTube 內建全螢幕後，切畫面被系統隱藏通知暫停）
    // =====================================================================

    private static final class BackgroundFrameLayout extends FrameLayout {
        private boolean keepVisible;

        BackgroundFrameLayout(Context context) {
            super(context);
        }

        void setKeepVisible(boolean keepVisible) {
            this.keepVisible = keepVisible;
        }

        @Override
        public void dispatchWindowVisibilityChanged(int visibility) {
            if (keepVisible && visibility != View.VISIBLE) {
                super.dispatchWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.dispatchWindowVisibilityChanged(visibility);
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            if (keepVisible && visibility != View.VISIBLE) {
                super.onWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.onWindowVisibilityChanged(visibility);
        }

        @Override
        protected void dispatchVisibilityChanged(View changedView, int visibility) {
            if (keepVisible && visibility != View.VISIBLE) {
                super.dispatchVisibilityChanged(changedView, View.VISIBLE);
                return;
            }
            super.dispatchVisibilityChanged(changedView, visibility);
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            if (keepVisible && visibility != View.VISIBLE) {
                super.onVisibilityChanged(changedView, View.VISIBLE);
                return;
            }
            super.onVisibilityChanged(changedView, visibility);
        }

        @Override
        public void onVisibilityAggregated(boolean isVisible) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (keepVisible && !isVisible) {
                    super.onVisibilityAggregated(true);
                    return;
                }
                super.onVisibilityAggregated(isVisible);
            }
        }
    }
}
