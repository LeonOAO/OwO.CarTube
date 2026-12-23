# OwO CarTube v1.0.0

在 Android Auto **停車時**顯示 YouTube 的非官方 App。全新重寫，不含 CarStream 2.0.5 的 Firebase 遙測、Realm、root「Unlock」與廣告攔截程式。

> 證據標記：【已確認】有直接證據　【高度可信】依證據推論　【尚待驗證】需實機或實際建置　【未知】無法判定

---

## 1. 這個版本做了什麼

| 項目 | 作法 |
|---|---|
| Android Auto 投影 | 新寫的 `CarTubeService`（`CarActivityService`）與 `CarTubeActivity`（`CarActivity`），使用與 CarStream 相同的舊式投影入口 `CATEGORY_PROJECTION` |
| YouTube | 車機端 WebView 載入 `https://www.youtube.com/tv`；可切換網頁版、重新整理、返回、桌面／手機 UA |
| 登入 | **電視代碼登入**：手機端畫面載入 TV 版 → 顯示代碼 → 在手機瀏覽器開 `youtube.com/activate` 登入並輸入代碼。車機端共用同一份登入資料 |
| 行車安全 | 以車機回報的「行車狀態」判斷影片是否受限；沒有行車狀態才退回「駐車煞車」；兩者都沒有資料就**不載入、不播放**。行車中立即暫停並蓋上遮罩 |
| 網址限制 | 只允許 `https` 的 YouTube 網域；Google 登入頁會被擋並提示改用手機；其他網址一律不轉交其他 App |
| 隱私 | 唯一權限 `INTERNET`；沒有 Firebase、Realm、推播、廣告 ID、定位、電話、儲存空間、麥克風；不開 `addJavascriptInterface`；`allowBackup=false`；不允許明文流量 |

### 與 CarStream 2.0.5 的差異

| | CarStream 2.0.5 | OwO CarTube |
|---|---|---|
| 遙測／分析 | Firebase Analytics、Crash、FCM、安裝來源 | 無 |
| 權限 | 5 個（含 `RECORD_AUDIO`、`READ_EXTERNAL_STORAGE`） | 1 個 |
| root | `unlock()` 以 root 修改 Google Play 服務資料庫 | 無 |
| 登入方式 | 在 WebView 內登入 | 電視代碼（Google 官方流程） |
| 行車限制 | 無 | 有，失敗即關閉 |
| 相依 | Realm、ExoPlayer、OkHttp、RxJava、Support Library… | 只有 `aauto-sdk` 與一個為了解析型別的 `androidx.fragment` |

---

## 2. 驗證狀態（請務必看）

| 層級 | 結果 |
|---|---|
| 單元測試（JVM，13 項） | ✅ 通過：行車判斷、網址白名單、UA 產生 |
| 型別檢查 | ✅ 通過，但是**對手寫的 Android 與 SDK 假類別**編譯，不是真的 Android 建置 |
| SDK 符號比對 | ✅ 本 App 用到的 36 個 SDK 成員，全部在 CarStream 2.0.5 的真實 dex 中找到（含繼承而來的方法） |
| XML／資源／manifest 連結 | ✅ 通過 |
| 遙測 API 掃描 | ✅ 原始碼中沒有 Firebase／Realm／Runtime.exec／DexClassLoader／addJavascriptInterface／電話／定位／通訊錄 |
| **Gradle 真實建置** | ❌ **尚未做**（沙箱連不上 Google Maven、JitPack、Gradle） |
| **實機 / Android Auto / DHU** | ❌ **尚未做** |

第一次建置很可能需要你貼錯誤回來修，這是預期內的。

---

## 3. 建置

需求：JDK 17、Android Studio（或 Gradle 8.7 + Android SDK 34）。專案沒有附 Gradle Wrapper（沙箱無法下載）；Android Studio 開啟後會處理。

**方法 A：Android Studio** — 開啟本資料夾 → 等 Sync → `Build > Build Bundle(s) / APK(s) > Build APK(s)`。

**方法 B：GitHub Actions** — 推到 GitHub，`.github/workflows/build.yml` 會跑單元測試並產生 APK（Artifacts）。

**方法 C：命令列** — `gradle :app:testDebugUnitTest :app:assembleRelease`，輸出在 `app/build/outputs/apk/release/`。

### 簽章（重要）

不設定時 release 會用 debug 金鑰，**每台電腦、每次 CI 的 debug 金鑰都不同**，之後更新會因簽章不同而裝不上。請做一把自己的金鑰並一直沿用：

```
keytool -genkeypair -keystore cartube.jks -alias cartube -keyalg RSA -keysize 2048 -validity 10000
```

本機使用（Windows CMD 範例）：

```
set CARTUBE_KEYSTORE=C:\path\cartube.jks
set CARTUBE_STORE_PASSWORD=你的密碼
set CARTUBE_KEY_ALIAS=cartube
set CARTUBE_KEY_PASSWORD=你的密碼
```

GitHub Actions：把金鑰做 base64 後存成 Secrets：`CARTUBE_KEYSTORE_B64`、`CARTUBE_STORE_PASSWORD`、`CARTUBE_KEY_ALIAS`、`CARTUBE_KEY_PASSWORD`。**不要把 `.jks` 提交進 repo**（已列入 `.gitignore`）。

### 如果 `aauto-sdk` 抓不到

`com.github.martoreto:aauto-sdk:v4.5` 來自 JitPack，是 2018 年後沒人維護的套件，現在還抓不抓得到【尚待驗證】。若失敗，建置錯誤會停在 `Could not resolve com.github.martoreto:aauto-sdk`；請把完整錯誤貼回來。

---

## 4. 安裝與啟用

1. **安裝必須讓系統記錄「安裝來源 = Google Play」**，Android Auto 才會接受（原理見 UnknownAuto 與 AAAD 的說明）。
   - **AAAD 只能安裝它自己清單內的 App**，通常裝不了你自己建置的 APK。
   - 建議用 **UnknownAuto**（MIT、離線、無分析，Android 11+，需先啟動 Shizuku），選本 APK 安裝。
   - 若手機上已有同套件但簽章不同的版本，要先解除安裝。
2. 手機：設定 → Android Auto → 最下方連按「版本」**10 次** → 右上 ⋮ → 開發人員設定 → 勾選「未知來源」。
3. 連接車機 → Android Auto「自訂啟動器」勾選 OwO CarTube。找不到時完全關閉 Android Auto 再連線。

> 「未知來源」開關依 Google 文件適用於媒體、訊息通知與停車類 App，**不包含**用 Car App Library 做的 App。本 App 走舊式投影入口，這個開關對它是否有影響【未知】；兩種狀態都請測。

## 5. 登入 YouTube

1. 手機開 OwO CarTube → 「載入 TV 版」。
2. 在畫面選單選「登入」，會出現一組代碼。
3. 按「開啟輸入代碼頁」→ 在手機瀏覽器登入 Google → 輸入代碼。
4. 手機畫面「重新整理」，確認已顯示你的帳號。車機端共用這份登入。
5. 「登出並清除登入資料」會清掉 Cookie 與網站資料。

不要在 WebView 內輸入 Google 密碼：Google 會封鎖內嵌 WebView 登入，本 App 也刻意不做偽裝，遇到登入頁會直接擋下並提示。

## 6. 車機端操作

- 右上角 ☰ → 返回、TV 版、網頁版、重新整理、桌面／手機 UA（6 秒後自動收起）。
- 旋鈕與方向鍵會轉給網頁（TV 介面以方向鍵操作）；返回鍵會先關全螢幕、再網頁返回。
- 遮罩出現時會顯示「判斷依據」，方便你回報問題。

---

## 7. 已知限制與風險

1. **非官方**：Google 官方文件目前只開放 Android Auto 的「停車遊戲」類別，第三方影片不支援；官方 YouTube 已開始分批推出 Android Auto 版（手機需 Android 17 以上、特定車款）。本 App 是否仍能被 Android Auto 接受取決於 Google Play 服務的行為，隨時可能失效。【高度可信】
2. **Android 14 以上相容性不明**：AAAD 文件寫到相容性不確定；2026 年也有回報新版 Android Auto 會把側載 App 從啟動器移除。【未知】
3. **車機不一定提供行車狀態**：若 `DRIVING_STATUS` 與 `PARKING_BRAKE` 都不支援，本 App 會一直顯示遮罩而不播放（遮罩會說明原因）。這是刻意的失敗即關閉設計。【尚待驗證：你的車】
4. **TV 版在 WebView 的呈現未實測**，桌面 UA 的作用也未驗證；有切換鈕可以兩種都試。
5. WebView 是 Google 的系統元件，可能依系統設定與 Google 服務連線（例如 Safe Browsing、元件更新），不在本 App 控制範圍內。
6. 使用 YouTube 的非官方用戶端可能違反其服務條款，請自行評估。
7. 請只在停車時使用。

## 8. 第一次實機測試清單

1. 建置成功並安裝（記錄任何建置錯誤）。
2. 手機登入流程走完一次，截圖「已顯示帳號」。
3. 連上車機後 OwO CarTube 是否出現在啟動器。
4. 停車時遮罩消失、TV 版載入；遮罩上的「判斷依據」寫什麼。
5. 影片能播放、全螢幕可進出、旋鈕或觸控可操作。
6. 開始行駛／換檔：影片是否立刻暫停、遮罩是否出現（**用安全的方式測，不要在行駛中操作手機或車機**）。
7. 用 PCAPdroid 看連線主機：預期只有 youtube／google／gstatic／ytimg／googlevideo 一類。

## 9. 專案結構

```
app/src/main/java/io/github/owo/cartube/
  CarTubeService.java      Android Auto 投影入口
  CarTubeActivity.java     車機畫面、遮罩、工具列、感測器
  PhoneActivity.java       手機端：登入、說明、清除資料
  WebConfig.java           WebView 安全設定（兩端共用）
  GuardedWebViewClient.java / VideoChromeClient.java
  DrivingPolicy.java       行車判斷（純 Java，有單元測試）
  UrlPolicy.java           網址白名單（純 Java，有單元測試）
  UserAgents.java          桌面 UA 產生（純 Java，有單元測試）
  Texts.java               所有畫面文字
tools/check_sdk_symbols.py 比對 SDK 成員是否存在於真實 dex
```

授權：MIT（見 `LICENSE`）。`aauto-sdk` 不在本專案內，授權依其自身。
