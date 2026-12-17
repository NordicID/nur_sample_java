package com.nordicid.sampleapp.accessory;

/**
 * The distances between which the sensor does not change its mind. With one limit, an object at that distance would
 * be detected and gone again and again.
 *
 * @param nearMm an object that is closer than this is detected
 * @param goneMm an object that is farther away than this is gone
 */
public record DistanceLimits(int nearMm, int goneMm) {
    public DistanceLimits {
        if (nearMm > goneMm) {
            throw new IllegalArgumentException(
                    "The limit for \"gone\" must not be lower than the one for \"detected\".");
        }
    }
}
