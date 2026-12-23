# PROJECT_STATE — OwO CarTube v1.0.0

## 目標
Android Auto 停車時顯示 YouTube；可登入；無遙測；以非官方的舊式投影入口實作；安裝需「安裝來源 = Google Play」。

## 已確認（有證據）
- 舊式投影 API（`CarActivityService`/`CarActivity`、`CarSensorManager` 等）36 個成員已逐一對照 CarStream 2.0.5 真實 dex，全部存在。
- 2.0.5 的 `automotive_app_desc.xml` 為 service / projection / notification / media，本專案沿用。
- 2.0.5 呼叫 `setIgnoreConfigChanges(512)`；本專案用 `ActivityInfo.CONFIG_UI_MODE`（= 0x200 = 512）。
- 單元測試 13 項通過（JVM）。型別檢查通過（對手寫 stub）。

## 尚待驗證（第一個未完成步驟 = 真實建置）
1. `gradle :app:testDebugUnitTest :app:assembleRelease` 是否成功；`com.github.martoreto:aauto-sdk:v4.5` 是否仍可從 JitPack 取得。
2. 安裝（UnknownAuto + Shizuku）後 OwO CarTube 是否出現在 Android Auto 啟動器；「未知來源」開或關的差異。
3. 車機是否回報 `DRIVING_STATUS` 或 `PARKING_BRAKE`（遮罩的「判斷依據」會顯示）。
4. TV 版在 WebView 的登入畫面、桌面 UA 是否必要；電視代碼登入全流程。
5. 影片播放、全螢幕、旋鈕／觸控操作；行駛時是否立即暫停。

## 設計決定（不要隨意改）
- 失敗即關閉：沒有車輛狀態就不載入、不播放。
- 不在 WebView 內登入 Google，也不偽裝來繞過；登入一律在手機瀏覽器完成。
- 不使用 Fragment / Support Library；畫面以程式建立。
- 主框架導覽只允許 https 的 YouTube 網域。

## 回報建置錯誤時請附
完整 Gradle 輸出、Android Studio 與 JDK 版本、是否使用本專案提供的 `settings.gradle`。
