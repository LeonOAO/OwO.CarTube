package io.github.owo.cartube;

/**
 * 已停用所有車機感測器檢查，一律允許載入與播放。
 */
public final class DrivingPolicy {

    /** 判斷結果的原因代碼。 */
    public enum Reason {
        ALLOWED_ALWAYS("已停用車機感測器檢查");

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

    /** 不論輸入值為何，一律允許。 */
    public static Decision decide(Boolean videoRestricted, Boolean parkingBrakeEngaged) {
        return new Decision(true, Reason.ALLOWED_ALWAYS);
    }
}
