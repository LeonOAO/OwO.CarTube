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
    private static final String KEY_VIDEO_SCALE_MODE = "video_scale_mode";

    private static final int SCALE_ORIGINAL = 0; // 原始尺寸
    private static final int SCALE_STRETCH = 1;  // 畫面延展
    private static final int SCALE_FILL = 2;     // 畫面填滿
    private static final float TV_ASPECT_RATIO = 16f / 9f;
    private static final float TV_EDGE_OVERSCAN = 1.005f; // 補償 1~2px 取整縫隙

    /**
     * 畫面比例控制腳本（0 = 原始尺寸、1 = 畫面延展、2 = 畫面填滿）。
     * 全程使用行內樣式與 transform，避開 YouTube 電視版 CSP 封鎖 <style> 標籤，
     * 並解除外層 16:9 容器裁切與持續監聽 SPA 換片重設。
     */
    private static final String JS_VIDEO_SCALE_TEMPLATE =
            "(() => {const mode = __MODE__;if (!window.__owoScaleCtrl) {const ctrl = {mode: 0,applying: false,rafId: 0,timerId: "
            + "0,docModified: false,saveProp(el, prop, key) {if (el.dataset[key] === undefined) {el.dataset[key] = JSON.stringify([ "
            + "el.style.getPropertyValue(prop),el.style.getPropertyPriority(prop) ]);}},restoreProp(el, prop, key) {const raw "
            + "= el.dataset[key];if (raw !== undefined) {try {const pair = JSON.parse(raw);if (pair[0]) el.style.setProperty(prop,"
            + " pair[0], pair[1] || '');else el.style.removeProperty(prop);} catch (e) {el.style.removeProperty(prop);}delete "
            + "el.dataset[key];}},restoreAll() {document.querySelectorAll('[data-owo-vid=\"1\"]').forEach(v => {this.restoreProp(v,"
            + " 'object-fit', 'owoOrigFit');this.restoreProp(v, 'transform', 'owoOrigTransform');this.restoreProp(v, 'transform-origin',"
            + " 'owoOrigOrigin');this.restoreProp(v, 'max-width', 'owoOrigMaxW');this.restoreProp(v, 'max-height', 'owoOrigMaxH');"
            + "delete v.dataset.owoVid;delete v.dataset.owoAppliedTransform;});document.querySelectorAll('[data-owo-anc=\"1\"]').forEach(p "
            + "=> {this.restoreProp(p, 'overflow', 'owoOrigOverflow');this.restoreProp(p, 'overflow-x', 'owoOrigOverflowX');this.restoreProp(p,"
            + " 'overflow-y', 'owoOrigOverflowY');this.restoreProp(p, 'clip-path', 'owoOrigClip');this.restoreProp(p, 'contain',"
            + " 'owoOrigContain');delete p.dataset.owoAnc;});if (this.docModified && document.documentElement) {this.restoreProp(document.documentElement,"
            + " 'overflow', 'owoOrigDocOverflow');this.docModified = false;}},unlockAncestors(v) {let p = v.parentElement;while "
            + "(p && p !== document.documentElement) {const cs = getComputedStyle(p);const needsUnlock = cs.overflow !== 'visible' "
            + "|| cs.overflowX !== 'visible' || cs.overflowY !== 'visible' || (cs.clipPath && cs.clipPath !== 'none') || (cs.contain "
            + "&& cs.contain !== 'none');if (needsUnlock || p.dataset.owoAnc === '1') {p.dataset.owoAnc = '1';this.saveProp(p,"
            + " 'overflow', 'owoOrigOverflow');this.saveProp(p, 'overflow-x', 'owoOrigOverflowX');this.saveProp(p, 'overflow-y',"
            + " 'owoOrigOverflowY');this.saveProp(p, 'clip-path', 'owoOrigClip');this.saveProp(p, 'contain', 'owoOrigContain');"
            + "p.style.setProperty('overflow', 'visible', 'important');p.style.setProperty('overflow-x', 'visible', 'important');"
            + "p.style.setProperty('overflow-y', 'visible', 'important');p.style.setProperty('clip-path', 'none', 'important');"
            + "p.style.setProperty('contain', 'none', 'important');}p = p.parentElement;}if (document.documentElement) {const "
            + "d = document.documentElement;this.saveProp(d, 'overflow', 'owoOrigDocOverflow');d.style.setProperty('overflow',"
            + " 'hidden', 'important');this.docModified = true;}},apply() {if (this.applying) return;this.applying = true;try "
            + "{if (this.mode === 0) {this.restoreAll();return;}const vw = window.innerWidth;const vh = window.innerHeight;if "
            + "(!vw || !vh) return;const isTv = location.pathname.startsWith('/tv');const isFs = !!(document.fullscreenElement "
            + "|| document.webkitFullscreenElement);const videos = Array.from(document.querySelectorAll('video'));let v = null;"
            + "let bestArea = 0;for (const cand of videos) {const cr = cand.getBoundingClientRect();if (cr.width < 100 || cr.height "
            + "< 100) continue;const area = cr.width * cr.height;if (area > bestArea) {bestArea = area;v = cand;}}if (!v) {this.restoreAll();"
            + "return;}const videoAR = (v.videoWidth > 0 && v.videoHeight > 0) ? (v.videoWidth / v.videoHeight) : (16 / 9);const "
            + "viewportAR = vw / vh;let tw = vw;let th = vh;if (this.mode === 2) {if (viewportAR > videoAR) {tw = vw;th = vw "
            + "/ videoAR;} else {th = vh;tw = vh * videoAR;}}const tl = (vw - tw) / 2;const tt = (vh - th) / 2;if (v.dataset.owoVid "
            + "=== '1' && v.style.getPropertyValue('object-fit') === 'fill') {const cur = v.getBoundingClientRect();if (Math.abs(cur.left "
            + "- tl) <= 2 && Math.abs(cur.top - tt) <= 2 && Math.abs(cur.width - tw) <= 3 && Math.abs(cur.height - th) <= 3) "
            + "{this.unlockAncestors(v);return;}}if (v.dataset.owoVid === '1') {const curT = v.style.getPropertyValue('transform');"
            + "if (curT !== (v.dataset.owoAppliedTransform || '')) {v.dataset.owoOrigTransform = JSON.stringify([curT, v.style.getPropertyPriority('transform')]);"
            + "}this.restoreProp(v, 'transform', 'owoOrigTransform');this.restoreProp(v, 'transform-origin', 'owoOrigOrigin');"
            + "this.restoreProp(v, 'max-width', 'owoOrigMaxW');this.restoreProp(v, 'max-height', 'owoOrigMaxH');}const r = v.getBoundingClientRect();"
            + "const qualifies = isTv ? (r.width >= vw * 0.5 || r.height >= vh * 0.5) : (isFs || (r.width >= vw * 0.85 && r.height "
            + ">= vh * 0.85));if (!qualifies || r.width < 100 || r.height < 100) {this.restoreAll();return;}v.dataset.owoVid "
            + "= '1';this.saveProp(v, 'object-fit', 'owoOrigFit');this.saveProp(v, 'transform', 'owoOrigTransform');this.saveProp(v,"
            + " 'transform-origin', 'owoOrigOrigin');this.saveProp(v, 'max-width', 'owoOrigMaxW');this.saveProp(v, 'max-height',"
            + " 'owoOrigMaxH');let origT = '';try {origT = (JSON.parse(v.dataset.owoOrigTransform || '[\"\",\"\"]')[0] || '').trim();"
            + "} catch (e) {}if (origT === 'none') origT = '';this.unlockAncestors(v);const sx = tw / r.width;const sy = th / "
            + "r.height;let ax = v.offsetWidth > 0 ? (r.width / v.offsetWidth) : 1;let ay = v.offsetHeight > 0 ? (r.height / "
            + "v.offsetHeight) : 1;if (!isFinite(ax) || ax <= 0.05) ax = 1;if (!isFinite(ay) || ay <= 0.05) ay = 1;let tx = (vw "
            + "/ 2 - (r.left + r.width / 2)) / ax;let ty = (vh / 2 - (r.top + r.height / 2)) / ay;const buildT = (x, y) => {const "
            + "pref = 'translate(' + x.toFixed(2) + 'px, ' + y.toFixed(2) + 'px) scale(' + sx.toFixed(4) + ', ' + sy.toFixed(4) "
            + "+ ')';return origT ? (pref + ' ' + origT) : pref;};v.style.setProperty('object-fit', 'fill', 'important');v.style.setProperty('transform-origin',"
            + " 'center center', 'important');v.style.setProperty('max-width', 'none', 'important');v.style.setProperty('max-height',"
            + " 'none', 'important');v.style.setProperty('transform', buildT(tx, ty), 'important');const r2 = v.getBoundingClientRect();"
            + "const errX = vw / 2 - (r2.left + r2.width / 2);const errY = vh / 2 - (r2.top + r2.height / 2);if (Math.abs(errX) "
            + "> 2 || Math.abs(errY) > 2) {tx += errX / ax;ty += errY / ay;v.style.setProperty('transform', buildT(tx, ty), 'important');"
            + "}v.dataset.owoAppliedTransform = v.style.getPropertyValue('transform');} catch (e) {} finally {this.applying = "
            + "false;}},schedule() {if (this.applying || this.rafId) return;this.rafId = requestAnimationFrame(() => {this.rafId "
            + "= 0;this.apply();});},setMode(m) {this.mode = m;if (this.timerId) {clearInterval(this.timerId);this.timerId = "
            + "0;}this.apply();if (m !== 0) {this.timerId = setInterval(() => this.apply(), 1000);}}};const obs = new MutationObserver(() "
            + "=> {if (ctrl.mode !== 0) ctrl.schedule();});if (document.documentElement) {obs.observe(document.documentElement,"
            + " {subtree: true,childList: true,attributes: true,attributeFilter: ['style', 'class'] });}const onEvt = () => {"
            + " if (ctrl.mode !== 0) ctrl.schedule(); };window.addEventListener('resize', onEvt);document.addEventListener('loadedmetadata',"
            + " onEvt, true);document.addEventListener('playing', onEvt, true);document.addEventListener('fullscreenchange', "
            + "onEvt, true);document.addEventListener('webkitfullscreenchange', onEvt, true);window.__owoScaleCtrl = ctrl;}window.__owoScaleCtrl.setMode(mode);"
            + "})();";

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
    private Button scaleButton;

    // ---- 狀態 ----
    private Handler uiHandler;
    private SharedPreferences prefs;
    private boolean pageRequested;
    private boolean desktopUa;
    private int videoScaleMode;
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
        if (prefs.contains(KEY_VIDEO_SCALE_MODE)) {
            videoScaleMode = prefs.getInt(KEY_VIDEO_SCALE_MODE, SCALE_ORIGINAL);
            if (videoScaleMode < SCALE_ORIGINAL || videoScaleMode > SCALE_FILL) {
                videoScaleMode = SCALE_ORIGINAL;
            }
        } else {
            // 相容舊版布林設定：舊版曾開啟滿版則預設對應到「畫面填滿」
            videoScaleMode = prefs.getBoolean(KEY_VIDEO_COVER, false) ? SCALE_FILL : SCALE_ORIGINAL;
        }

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
            applyVideoScaleMode();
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
        root.setClipChildren(true);
        root.setClipToPadding(true);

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

    /** 監聽視窗尺寸變化（例如 Coolwalk 分割視窗縮放），確保 ☰ 與選單不會跑到畫面外，並重算影片比例。 */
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
                    applyNativeTvScale();
                } else if (width != oldWidth || height != oldHeight) {
                    menuButton.setX(clampX(menuButton.getX()));
                    menuButton.setY(clampY(menuButton.getY()));
                    applyVideoScaleMode();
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
        scaleButton = addBarButton(scaleModeLabel(videoScaleMode), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                videoScaleMode = (videoScaleMode + 1) % 3;
                prefs.edit().putInt(KEY_VIDEO_SCALE_MODE, videoScaleMode).apply();
                scaleButton.setText(scaleModeLabel(videoScaleMode));
                applyVideoScaleMode();
                String toastMsg = "畫面比例：" + scaleModeLabel(videoScaleMode);
                if (WebConfig.isTvUserAgent(webView) && videoScaleMode != SCALE_ORIGINAL && webView != null) {
                    toastMsg += String.format(
                            java.util.Locale.US,
                            " (%.2fx/%.2fx)",
                            webView.getScaleX(),
                            webView.getScaleY()
                    );
                }
                showCarToast(toastMsg, Toast.LENGTH_SHORT);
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
                        applyVideoScaleMode();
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

    private static String scaleModeLabel(int mode) {
        switch (mode) {
            case SCALE_STRETCH:
                return "畫面延展";
            case SCALE_FILL:
                return "畫面填滿";
            case SCALE_ORIGINAL:
            default:
                return "原始尺寸";
        }
    }

    /** 套用三段畫面比例模式：原始尺寸（0）／畫面延展（1）／畫面填滿（2）。 */
    private void applyVideoScaleMode() {
        if (webView == null) {
            return;
        }
        if (WebConfig.isTvUserAgent(webView)) {
            // 電視模式：直接以 Android 原生 View 縮放整層 WebView，
            // 讓電視首頁、選單、搜尋與影片播放頁同步消除左右黑邊，不受 CSP 或無 <video> 限制。
            applyNativeTvScale();
            // 關閉 JS <video> 縮放，避免與原生縮放疊加造成雙重放大
            String resetJs = JS_VIDEO_SCALE_TEMPLATE.replace("__MODE__", "0");
            webView.evaluateJavascript(resetJs, null);
        } else {
            // 瀏覽器模式：維持 WebView 原尺寸，由 JS 針對全螢幕影片套用比例縮放
            resetNativeWebViewScale();
            String js = JS_VIDEO_SCALE_TEMPLATE.replace("__MODE__", String.valueOf(videoScaleMode));
            webView.evaluateJavascript(js, null);
        }
    }

    private void resetNativeWebViewScale() {
        if (webView == null) {
            return;
        }
        webView.setScaleX(1f);
        webView.setScaleY(1f);
    }

    /**
     * 電視模式原生縮放：YouTube TV（Leanback）固定以 16:9 置中繪製整個畫面（含首頁與播放頁）。
     * 依車機視窗與 16:9 的比例差，從畫面中心直接縮放 WebView：
     * - 原始尺寸：1x / 1x
     * - 畫面延展：僅延展黑邊軸向，消除黑邊且完全不裁切上下內容
     * - 畫面填滿：等比放大消除黑邊，保持原始比例不變形
     */
    private void applyNativeTvScale() {
        if (webView == null) {
            return;
        }
        if (!WebConfig.isTvUserAgent(webView) || videoScaleMode == SCALE_ORIGINAL) {
            resetNativeWebViewScale();
            return;
        }
        int w = webView.getWidth();
        int h = webView.getHeight();
        if (w <= 0 || h <= 0) {
            if (root != null) {
                w = root.getWidth();
                h = root.getHeight();
            }
            if (w <= 0 || h <= 0) {
                webView.post(new Runnable() {
                    @Override
                    public void run() {
                        applyNativeTvScale();
                    }
                });
                return;
            }
        }

        float viewAspect = (float) w / (float) h;
        float scaleX = 1f;
        float scaleY = 1f;

        if (viewAspect > TV_ASPECT_RATIO + 0.01f) {
            // 超寬螢幕（左右有黑邊）
            float ratio = (viewAspect / TV_ASPECT_RATIO) * TV_EDGE_OVERSCAN;
            if (videoScaleMode == SCALE_STRETCH) {
                scaleX = ratio;
                scaleY = 1f;
            } else if (videoScaleMode == SCALE_FILL) {
                scaleX = ratio;
                scaleY = ratio;
            }
        } else if (viewAspect < TV_ASPECT_RATIO - 0.01f) {
            // 較窄螢幕（例如 Coolwalk 分割視窗，上下有黑邊）
            float ratio = (TV_ASPECT_RATIO / viewAspect) * TV_EDGE_OVERSCAN;
            if (videoScaleMode == SCALE_STRETCH) {
                scaleX = 1f;
                scaleY = ratio;
            } else if (videoScaleMode == SCALE_FILL) {
                scaleX = ratio;
                scaleY = ratio;
            }
        }

        webView.setPivotX(w / 2f);
        webView.setPivotY(h / 2f);
        webView.setScaleX(scaleX);
        webView.setScaleY(scaleY);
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
        applyVideoScaleMode();
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                applyKeepAliveScript();
                applyVideoScaleMode();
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
                    applyVideoScaleMode();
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
            applyVideoScaleMode();
            uiHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    applyVideoScaleMode();
                }
            }, 300L);
        }

        @Override
        public void onExitFullscreen() {
            exitFullscreen();
            applyVideoScaleMode();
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
                float sx = Math.max(1f, target.getScaleX());
                float sy = Math.max(1f, target.getScaleY());
                float dx = (e2.getX() - e1.getX()) * sx;
                float dy = (e2.getY() - e1.getY()) * sy;
                float vx = velocityX * sx;
                float vy = velocityY * sy;

                if (Math.abs(dx) > Math.abs(dy)) {
                    if (Math.abs(dx) > minDistancePx && Math.abs(vx) > minVelocityPx) {
                        // 手指往左滑 -> 右移焦點；往右滑 -> 左移焦點
                        dispatchDpadKey(target, dx < 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
                        return true;
                    }
                } else {
                    if (Math.abs(dy) > minDistancePx && Math.abs(vy) > minVelocityPx) {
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
