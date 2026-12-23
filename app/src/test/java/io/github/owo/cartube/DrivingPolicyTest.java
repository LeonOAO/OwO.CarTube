package io.github.owo.cartube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DrivingPolicyTest {

    @Test
    public void noDataIsAllowed() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(null, null);
        assertTrue(d.allowed);
        assertEquals(DrivingPolicy.Reason.ALLOWED_ALWAYS, d.reason);
    }

    @Test
    public void drivingStatusUnrestrictedIsAllowed() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(false, null);
        assertTrue(d.allowed);
        assertEquals(DrivingPolicy.Reason.ALLOWED_ALWAYS, d.reason);
    }

    @Test
    public void drivingStatusRestrictedIsAllowed() {
        DrivingPolicy.Decision d = DrivingPolicy.decide(true, null);
        assertTrue(d.allowed);
        assertEquals(DrivingPolicy.Reason.ALLOWED_ALWAYS, d.reason);
    }

    @Test
    public void parkingBrakeStatesAreAllAllowed() {
        assertTrue(DrivingPolicy.decide(true, true).allowed);
        assertTrue(DrivingPolicy.decide(false, false).allowed);
        assertTrue(DrivingPolicy.decide(null, true).allowed);
        assertTrue(DrivingPolicy.decide(null, false).allowed);
    }
}
