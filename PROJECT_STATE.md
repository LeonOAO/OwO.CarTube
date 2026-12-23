# PROJECT_STATE — OwO CarTube v1.0.0 (no-sensors)

## 目標
Android Auto 顯示 YouTube；可登入；無遙測；以非官方的舊式投影入口實作；安裝需「安裝來源 = Google Play」。
已移除所有車機感測器檢查（`Car`、`CarSensorManager`、`DRIVING_STATUS`、`PARKING_BRAKE`）與行車遮罩。

## 已確認（有證據）
- 2.0.5 的 `automotive_app_desc.xml` 為 service / projection / notification / media，本專案沿用。
- 2.0.5 呼叫 `setIgnoreConfigChanges(512)`；本專案用 `ActivityInfo.CONFIG_UI_MODE`（= 0x200 = 512）。
- 已更新 `CarTubeActivity.java`、`DrivingPolicy.java`、`DrivingPolicyTest.java`、`Texts.java`、`tools/check_sdk_symbols.py`。

## 尚待驗證（第一個未完成步驟 = 真實建置）
1. `gradle :app:testDebugUnitTest :app:assembleRelease` 是否成功；`com.github.martoreto:aauto-sdk:v4.5` 是否仍可從 JitPack 取得。
2. 安裝（UnknownAuto + Shizuku）後 OwO CarTube 是否出現在 Android Auto 啟動器；「未知來源」開或關的差異。
3. TV 版在 WebView 的登入畫面、桌面 UA 是否必要；電視代碼登入全流程。
4. 影片播放、全螢幕、旋鈕／觸控操作。

## 設計決定（不要隨意改）
- 不使用任何車機感測器檢查，啟動後直接載入並顯示 YouTube。
- 不在 WebView 內登入 Google，也不偽裝來繞過；登入一律在手機瀏覽器完成。
- 不使用 Fragment / Support Library；畫面以程式建立。
- 主框架導覽只允許 https 的 YouTube 網域。
