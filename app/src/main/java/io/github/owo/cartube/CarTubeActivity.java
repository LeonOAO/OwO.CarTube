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
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.support.car.Car;
import android.support.car.CarConnectionCallback;
import android.support.car.hardware.CarSensorEvent;
import android.support.car.hardware.CarSensorManager;

import com.google.android.apps.auto.sdk.CarActivity;
import com.google.android.apps.auto.sdk.CarToast;
import com.google.android.apps.auto.sdk.StatusBarController;

/**
 * 車機端畫面（投影到 Android Auto 的 Activity）。
 *
 * 畫面由下到上：WebView → 全螢幕影片層 → ☰ 按鈕與工具列 → 行車遮罩。
 * 遮罩在最上層，行車中或沒有車輛狀態時會蓋住並攔截所有觸控。
 * 不使用 Fragment、不使用 Support Library，降低與舊版 SDK 的相容問題。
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
    private LinearLayout bar;
    private Button uaButton;
    private LinearLayout gate;
    private TextView gateTitle;
    private TextView gateHint;
    private TextView gateReason;

    // ---- 狀態 ----
    private Handler uiHandler;
    private SharedPreferences prefs;
    private boolean pageRequested;     // 是否已經載入過首頁（第一次允許播放才載入）
    private boolean desktopUa;

    // ---- 車輛連線（狀態只在主執行緒讀寫，感測器事件以 carSession 過濾後 post 回主執行緒）----
    private boolean started;
    private volatile int carSession;
    private Car car;
    private volatile CarSensorManager sensorManager;
    private CarSensorManager.OnSensorChangedListener sensorListener;
    private Boolean videoRestricted;       // null = 沒有資料
    private Boolean parkingBrakeEngaged;   // null = 沒有資料
    private boolean noSensors;             // 已連線，但車機兩種感測器都不支援

    private final Runnable hideBar = new Runnable() {
        @Override
        public void run() {
            bar.setVisibility(View.GONE);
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
        desktopUa = prefs.getBoolean(WebConfig.KEY_DESKTOP_UA, true);

        buildUi();
        setContentView(root);

        StatusBarController statusBar = getCarUiController().getStatusBarController();
        statusBar.hideAppHeader();
        statusBar.hideConnectivityLevel();

        evaluate();   // 一開始沒有資料 → 遮罩顯示「等待車輛狀態」
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        connectCar();
    }

    @Override
    public void onStop() {
        started = false;
        carSession++;
        uiHandler.removeCallbacksAndMessages(null);
        if (bar != null) {
            bar.setVisibility(View.GONE);
        }
        disconnectCar();
        videoRestricted = null;          // 下次回來要重新取得狀態，不沿用舊值
        parkingBrakeEngaged = null;
        noSensors = false;
        evaluate();
        super.onStop();
    }

    @Override
    public void onDestroy() {
        started = false;
        carSession++;
        uiHandler.removeCallbacksAndMessages(null);
        disconnectCar();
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
        if (gate != null && gate.getVisibility() == View.VISIBLE) {
            super.onBackPressed();
        } else if (customView != null) {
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
        if (webView == null || gate.getVisibility() == View.VISIBLE || keyCode == KeyEvent.KEYCODE_BACK) {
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
        webView.setWebChromeClient(new VideoChromeClient(chromeHost));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        root.addView(webView, new FrameLayout.LayoutParams(MATCH, MATCH));

        fullscreenHost = new FrameLayout(this);
        fullscreenHost.setBackgroundColor(Color.BLACK);
        fullscreenHost.setVisibility(View.GONE);
        root.addView(fullscreenHost, new FrameLayout.LayoutParams(MATCH, MATCH));

        buildBar();
        buildGate();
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
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setBackground(roundedBackground(0xE6202830, dp(14)));
        bar.setVisibility(View.GONE);

        addBarButton(Texts.BAR_BACK, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
                scheduleBarHide();
            }
        });
        addBarButton(Texts.BAR_TV, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(WebConfig.URL_TV);
            }
        });
        addBarButton(Texts.BAR_WEB, new View.OnClickListener() {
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
        uaButton = addBarButton(desktopUa ? Texts.UA_DESKTOP : Texts.UA_MOBILE, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                desktopUa = !desktopUa;
                prefs.edit().putBoolean(WebConfig.KEY_DESKTOP_UA, desktopUa).apply();
                WebConfig.setUserAgentMode(webView, desktopUa);
                uaButton.setText(desktopUa ? Texts.UA_DESKTOP : Texts.UA_MOBILE);
                webView.reload();
                scheduleBarHide();
            }
        });

        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        barParams.setMargins(dp(8), dp(80), dp(8), dp(8));
        root.addView(bar, barParams);
    }

    private void buildGate() {
        gate = new LinearLayout(this);
        gate.setOrientation(LinearLayout.VERTICAL);
        gate.setGravity(Gravity.CENTER);
        gate.setBackgroundColor(0xF2101418);
        gate.setClickable(true);   // 攔截所有觸控，遮罩顯示時底下的畫面碰不到

        gateTitle = makeText(28, Color.WHITE, true);
        gateHint = makeText(18, 0xFFC8D2DC, false);
        gateReason = makeText(14, 0xFF8EA0B2, false);
        gate.addView(gateTitle, new LinearLayout.LayoutParams(WRAP, WRAP));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        hintParams.topMargin = dp(12);
        gate.addView(gateHint, hintParams);
        LinearLayout.LayoutParams reasonParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        reasonParams.topMargin = dp(20);
        gate.addView(gateReason, reasonParams);

        root.addView(gate, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private Button addBarButton(String text, View.OnClickListener onClick) {
        Button button = makeButton(text);
        button.setOnClickListener(onClick);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(WRAP, dp(56));
        params.setMargins(dp(4), 0, dp(4), 0);
        bar.addView(button, params);
        return button;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setBackground(roundedBackground(0xCC2B3642, dp(12)));
        button.setMinWidth(dp(56));
        button.setMinHeight(dp(56));
        return button;
    }

    private TextView makeText(int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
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
    // 工具列
    // =====================================================================

    private void toggleBar() {
        if (bar.getVisibility() == View.VISIBLE) {
            bar.setVisibility(View.GONE);
            uiHandler.removeCallbacks(hideBar);
        } else {
            bar.setVisibility(View.VISIBLE);
            scheduleBarHide();
        }
    }

    private void scheduleBarHide() {
        uiHandler.removeCallbacks(hideBar);
        uiHandler.postDelayed(hideBar, BAR_AUTO_HIDE_MS);
    }

    private void load(String url) {
        pageRequested = true;
        webView.loadUrl(url);
        scheduleBarHide();
    }

    // =====================================================================
    // WebView 回呼
    // =====================================================================

    private final GuardedWebViewClient.Listener blockListener = new GuardedWebViewClient.Listener() {
        @Override
        public void onBlocked(UrlPolicy.Verdict verdict, String url) {
            Log.i(TAG, "blocked navigation: " + verdict);   // 不記錄完整網址，避免把瀏覽內容寫進 log
            String message = verdict == UrlPolicy.Verdict.BLOCK_SIGN_IN ? Texts.TOAST_SIGN_IN : Texts.TOAST_BLOCKED;
            CarToast.makeText(CarTubeActivity.this, message, Toast.LENGTH_LONG).show();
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
        webView.setWebChromeClient(new VideoChromeClient(chromeHost));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        root.addView(webView, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        CarToast.makeText(this, Texts.TOAST_RENDERER, Toast.LENGTH_SHORT).show();
        pageRequested = false;
        evaluate();
    }

    // =====================================================================
    // 車輛狀態與行車安全
    // =====================================================================

    private void connectCar() {
        if (car != null) {
            return;
        }
        final int session = ++carSession;
        final CarSensorManager.OnSensorChangedListener listener =
                new CarSensorManager.OnSensorChangedListener() {
                    @Override
                    public void onSensorChanged(CarSensorManager manager, CarSensorEvent event) {
                        handleSensorEvent(event, session);
                    }
                };
        sensorListener = listener;
        car = Car.createCar(this, new CarConnectionCallback() {
            @Override
            public void onConnected(Car connectedCar) {
                if (session != carSession) {
                    return;
                }
                try {
                    CarSensorManager manager = (CarSensorManager) connectedCar.getCarManager(Car.SENSOR_SERVICE);
                    if (session != carSession) {
                        return;
                    }
                    sensorManager = manager;
                    boolean drivingStatus = register(manager, CarSensorManager.SENSOR_TYPE_DRIVING_STATUS, listener, session);
                    boolean parkingBrake = register(manager, CarSensorManager.SENSOR_TYPE_PARKING_BRAKE, listener, session);
                    if (!drivingStatus && !parkingBrake) {
                        postNoSensors(session);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "sensor setup failed: " + e);
                    postState(null, null, session);
                }
            }

            @Override
            public void onDisconnected(Car disconnectedCar) {
                postState(null, null, session);   // 連線中斷 → 沒有資料 → 遮罩
            }
        });
        car.connect();
    }

    private void disconnectCar() {
        try {
            if (sensorManager != null && sensorListener != null) {
                sensorManager.removeListener(sensorListener);
            }
        } catch (Exception e) {
            Log.w(TAG, "removeListener failed: " + e);
        }
        sensorManager = null;
        sensorListener = null;
        try {
            if (car != null && (car.isConnected() || car.isConnecting())) {
                car.disconnect();
            }
        } catch (Exception e) {
            Log.w(TAG, "disconnect failed: " + e);
        }
        car = null;
    }

    /** 訂閱單一感測器並立刻讀取最新值；車子不支援的感測器略過。回傳 true = 有訂閱成功。 */
    private boolean register(CarSensorManager manager, int sensorType,
                             CarSensorManager.OnSensorChangedListener listener, int session) throws Exception {
        if (session != carSession) {
            return false;
        }
        if (!manager.isSensorSupported(sensorType)) {
            Log.i(TAG, "sensor " + sensorType + " not supported by this head unit");
            return false;
        }
        manager.addListener(listener, sensorType, CarSensorManager.SENSOR_RATE_NORMAL);
        if (session != carSession) {
            manager.removeListener(listener);
            return false;
        }
        CarSensorEvent latest = manager.getLatestSensorEvent(sensorType);
        if (latest != null) {
            handleSensorEvent(latest, session);
        }
        return true;
    }

    /** 兩種感測器都不支援：維持遮罩，並在遮罩上說明原因（不是當機）。 */
    private void postNoSensors(final int session) {
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!started || session != carSession) {
                    return;
                }
                noSensors = true;
                evaluate();
            }
        });
    }

    private void handleSensorEvent(final CarSensorEvent event, final int session) {
        if (event == null || session != carSession) {
            return;
        }
        Boolean restricted = null;
        Boolean brake = null;
        if (event.sensorType == CarSensorManager.SENSOR_TYPE_DRIVING_STATUS) {
            CarSensorEvent.DrivingStatusData data = event.getDrivingStatusData();
            if (data != null) {
                restricted = data.isVideoRestricted();
            }
        } else if (event.sensorType == CarSensorManager.SENSOR_TYPE_PARKING_BRAKE) {
            CarSensorEvent.ParkingBrakeData data = event.getParkingBrakeData();
            if (data != null) {
                brake = data.isEngaged;
            }
        }
        if (restricted == null && brake == null) {
            return;
        }
        final Boolean newRestricted = restricted;
        final Boolean newBrake = brake;
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!started || session != carSession) {
                    return;
                }
                if (newRestricted != null) {
                    videoRestricted = newRestricted;
                }
                if (newBrake != null) {
                    parkingBrakeEngaged = newBrake;
                }
                evaluate();
            }
        });
    }

    /** 直接覆寫兩個狀態（用於連線中斷或設定失敗）。 */
    private void postState(final Boolean restricted, final Boolean brake, final int session) {
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!started || session != carSession) {
                    return;
                }
                videoRestricted = restricted;
                parkingBrakeEngaged = brake;
                evaluate();
            }
        });
    }

    /** 依目前狀態決定遮罩、載入與暫停；只在主執行緒呼叫。 */
    private void evaluate() {
        if (gate == null || webView == null) {
            return;
        }
        DrivingPolicy.Decision decision = DrivingPolicy.decide(videoRestricted, parkingBrakeEngaged);
        if (decision.allowed) {
            gate.setVisibility(View.GONE);
            webView.onResume();
            if (!pageRequested) {
                load(WebConfig.URL_TV);   // 第一次確定可以看影片才載入首頁
            }
            webView.requestFocus();
        } else {
            boolean waiting = decision.reason == DrivingPolicy.Reason.DENIED_NO_DATA;
            gateTitle.setText(waiting ? Texts.GATE_TITLE_WAIT : Texts.GATE_TITLE_DRIVING);
            gateHint.setText(waiting ? Texts.GATE_HINT_WAIT : Texts.GATE_HINT_DRIVING);
            gateReason.setText(waiting && noSensors
                    ? Texts.GATE_NO_SENSORS
                    : Texts.GATE_REASON_PREFIX + decision.reason.label);
            if (bar != null) {
                bar.setVisibility(View.GONE);
            }
            uiHandler.removeCallbacks(hideBar);
            gate.setVisibility(View.VISIBLE);
            exitFullscreen();
            pauseMedia();
            webView.onPause();
        }
    }

    /** WebView.onPause() 不保證停止影音，所以另外用 JS 把頁面上的 video/audio 全部暫停。 */
    private void pauseMedia() {
        webView.evaluateJavascript(
                "(function(){var m=document.querySelectorAll('video,audio');"
                        + "for(var i=0;i<m.length;i++){try{m[i].pause();}catch(e){}}})();",
                null);
    }
}
