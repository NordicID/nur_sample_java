package com.nordicid.sampleapp.accessory;

import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurEventIOChange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistanceServiceTest {
    @Test
    void recognizesEventsOfDistanceSensor() {
        assertTrue(DistanceService.isDistanceEvent(event(true, 134)));
        assertFalse(DistanceService.isDistanceEvent(event(true, 1)), "another sensor");
        assertFalse(DistanceService.isDistanceEvent(event(false, 134)), "a pin with the same number");
        assertFalse(DistanceService.isDistanceEvent(event(false, AccessoryExtension.TRIGGER_SOURCE)), "the trigger");
    }

    @Test
    void goneLimitIsNotBelowNearLimit() {
        assertDoesNotThrow(() -> new DistanceLimits(400, 400));
        assertThrows(IllegalArgumentException.class, () -> new DistanceLimits(400, 399));
    }

    private static NurEventIOChange event(boolean sensor, int source) {
        NurEventIOChange event = new NurEventIOChange();
        event.sensor = sensor;
        event.source = source;
        return event;
    }
}
