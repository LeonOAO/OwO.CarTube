package io.github.owo.cartube;

import android.graphics.Bitmap;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;

/** 處理 HTML5 影片全螢幕；網頁要求的麥克風／相機等權限一律拒絕。 */
class VideoChromeClient extends WebChromeClient {

    interface Host {
        void onEnterFullscreen(View view, CustomViewCallback callback);

        void onExitFullscreen();
    }

    private final Host host;

    VideoChromeClient(Host host) {
        this.host = host;
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        host.onEnterFullscreen(view, callback);
    }

    @Override
    public void onHideCustomView() {
        host.onExitFullscreen();
    }

    @Override
    public Bitmap getDefaultVideoPoster() {
        // 回傳 1x1 透明圖，避免部分 WebView 版本在沒有海報時出現預設播放圖示或崩潰。
        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        request.deny();
    }
}
