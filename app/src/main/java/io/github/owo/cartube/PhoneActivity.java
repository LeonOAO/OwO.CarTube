package io.github.owo.cartube;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 手機端畫面：登入 YouTube（電視代碼）、Android Auto 設定說明、清除登入資料。
 *
 * 這裡的 WebView 與車機端的 WebView 屬於同一個 App，所以共用同一份 Cookie 與網站儲存；
 * 在手機完成電視代碼登入後，車機端就是已登入狀態。
 * Google 帳號密碼一律在手機的瀏覽器輸入，本 App 不經手。
 */
public class PhoneActivity extends Activity {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private WebView webView;
    private boolean desktopUa = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        desktopUa = getSharedPreferences(WebConfig.PREFS, MODE_PRIVATE)
                .getBoolean(WebConfig.KEY_DESKTOP_UA, true);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0F1720);
        scroll.setFillViewport(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(column, new ViewGroup.LayoutParams(MATCH, WRAP));

        column.addView(text(Texts.APP_NAME, 30, Color.WHITE, true));
        column.addView(text(Texts.PHONE_SUBTITLE, 14, 0xFF9FB1C3, false), topMargin(6));

        // ① 登入
        column.addView(text(Texts.PHONE_LOGIN_TITLE, 20, 0xFFFFD166, true), topMargin(28));
        column.addView(text(Texts.PHONE_LOGIN_BODY, 15, 0xFFD0DDED, false), topMargin(8));

        column.addView(button(Texts.PHONE_BTN_LOAD_TV, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadInPhone(WebConfig.URL_TV);
            }
        }), topMargin(12));
        column.addView(button(Texts.PHONE_BTN_ACTIVATE, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openInBrowser(WebConfig.URL_ACTIVATE);
            }
        }), topMargin(8));
        column.addView(button(Texts.PHONE_BTN_RELOAD, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.getUrl() == null) {
                    loadInPhone(WebConfig.URL_TV);
                } else {
                    webView.reload();
                }
            }
        }), topMargin(8));

        webView = createWebView();
        webView.setVisibility(View.GONE);
        column.addView(webView, topMargin(12, dp(420)));

        // ② Android Auto 設定
        column.addView(text(Texts.PHONE_AA_TITLE, 20, 0xFFFFD166, true), topMargin(28));
        column.addView(text(Texts.PHONE_AA_BODY, 15, 0xFFD0DDED, false), topMargin(8));

        // ③ 登出
        column.addView(button(Texts.PHONE_BTN_LOGOUT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WebConfig.clearLoginData(webView);
                toast(Texts.PHONE_LOGOUT_DONE);
            }
        }), topMargin(24));

        // ④ 安全與隱私
        column.addView(text(Texts.PHONE_SAFETY_TITLE, 20, 0xFFFFD166, true), topMargin(28));
        column.addView(text(Texts.PHONE_SAFETY_BODY, 14, 0xFFB8C6D4, false), topMargin(8));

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

    private WebView createWebView() {
        final WebView view = new WebView(this);
        WebConfig.apply(view, desktopUa);
        view.setWebViewClient(new GuardedWebViewClient(new GuardedWebViewClient.Listener() {
            @Override
            public void onBlocked(UrlPolicy.Verdict verdict, String url) {
                toast(verdict == UrlPolicy.Verdict.BLOCK_SIGN_IN ? Texts.TOAST_SIGN_IN : Texts.TOAST_BLOCKED);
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
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(url);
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

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
    }

    private Button button(String label, View.OnClickListener onClick) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF2B3642);
        background.setCornerRadius(dp(12));
        button.setBackground(background);
        button.setOnClickListener(onClick);
        return button;
    }

    private LinearLayout.LayoutParams topMargin(int topDp) {
        return topMargin(topDp, WRAP);
    }

    private LinearLayout.LayoutParams topMargin(int topDp, int heightPx) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, heightPx);
        params.topMargin = dp(topDp);
        return params;
    }
}
