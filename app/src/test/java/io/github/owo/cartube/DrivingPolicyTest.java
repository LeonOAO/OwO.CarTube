package io.github.owo.cartube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DrivingPolicyTest {

    @Test
    public void noDataIsDenied() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(null, null);
        assertFalse(d.allowed);
        assertEquals(DrivingPolicy.Reason.DENIED_NO_DATA, d.reason);
    }

    @Test
    public void drivingStatusUnrestrictedIsAllowed() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(false, null);
        assertTrue(d.allowed);
        assertEquals(DrivingPolicy.Reason.ALLOWED_DRIVING_STATUS, d.reason);
    }

    @Test
    public void drivingStatusRestrictedIsDenied() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(true, null);
        assertFalse(d.allowed);
        assertEquals(DrivingPolicy.Reason.DENIED_VIDEO_RESTRICTED, d.reason);
    }

    @Test
    public void drivingStatusWinsOverParkingBrake() {
        // 車機說影片受限，即使煞車拉起也不放行
        assertFalse(DrivingPolicy.decide(true, true).allowed);
        // 車機說可以看影片，以車機為準（不再要求煞車）
        assertTrue(DrivingPolicy.decide(false, false).allowed);
    }

    @Test
    public void parkingBrakeIsOnlyFallback() {
        assertTrue(DrivingPolicy.decide(null, true).allowed);
        DrivingPolicy.Decision d = DrivingPolicy.decide(null, false);
        assertFalse(d.allowed);
        assertEquals(DrivingPolicy.Reason.DENIED_PARKING_BRAKE_OFF, d.reason);
    }
}
