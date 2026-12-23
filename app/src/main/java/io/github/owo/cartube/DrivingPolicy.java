package io.github.owo.cartube;

/**
 * 行車安全判斷（純 Java，無 Android 相依，可直接在 JVM 單元測試）。
 *
 * 規則（失敗即關閉 / fail closed）：
 *   1. 若收到「行車狀態」(DRIVING_STATUS)：以車機自己的判斷為準，
 *      影片受限 = 不允許；影片不受限 = 允許。
 *   2. 若沒有行車狀態、但收到「駐車煞車」(PARKING_BRAKE)：煞車拉起才允許。
 *   3. 兩者都沒有資料：一律不允許（不猜測）。
 */
public final class DrivingPolicy {

    /** 判斷結果的原因代碼，會顯示在遮罩上方便除錯。 */
    public enum Reason {
        ALLOWED_DRIVING_STATUS("行車狀態：允許影片"),
        ALLOWED_PARKING_BRAKE("駐車煞車：已拉起"),
        DENIED_VIDEO_RESTRICTED("行車狀態：影片受限"),
        DENIED_PARKING_BRAKE_OFF("駐車煞車：未拉起"),
        DENIED_NO_DATA("尚未收到車輛狀態");

        public final String label;

        Reason(String label) {
            this.label = label;
        }
    }

    /** 不可變的判斷結果。 */
    public static final class Decision {
        public final boolean allowed;
        public final Reason reason;

        Decision(boolean allowed, Reason reason) {
            this.allowed = allowed;
            this.reason = reason;
        }
    }

    private DrivingPolicy() {
    }

    /**
     * @param videoRestricted     行車狀態是否限制影片；null = 沒有這項資料
     * @param parkingBrakeEngaged 駐車煞車是否拉起；null = 沒有這項資料
     */
    public static Decision decide(Boolean videoRestricted, Boolean parkingBrakeEngaged) {
        if (videoRestricted != null) {
            return videoRestricted
                    ? new Decision(false, Reason.DENIED_VIDEO_RESTRICTED)
                    : new Decision(true, Reason.ALLOWED_DRIVING_STATUS);
        }
        if (parkingBrakeEngaged != null) {
            return parkingBrakeEngaged
                    ? new Decision(true, Reason.ALLOWED_PARKING_BRAKE)
                    : new Decision(false, Reason.DENIED_PARKING_BRAKE_OFF);
        }
        return new Decision(false, Reason.DENIED_NO_DATA);
    }
}
