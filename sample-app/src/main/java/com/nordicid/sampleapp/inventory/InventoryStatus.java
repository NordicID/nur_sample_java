package com.nordicid.sampleapp.inventory;

/**
 * Whether the inventory runs.
 *
 * @param problem why the last command failed, in words for the user, or null if nothing is wrong
 */
public record InventoryStatus(boolean running, String problem) {
}
