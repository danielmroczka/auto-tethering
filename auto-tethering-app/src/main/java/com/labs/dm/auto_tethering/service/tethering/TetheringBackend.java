package com.labs.dm.auto_tethering.service.tethering;

import android.net.wifi.WifiConfiguration;

/**
 * Abstraction for controlling WiFi tethering and related radios across Android versions.
 */
public interface TetheringBackend {

    /**
     * Enables or disables WiFi hotspot tethering.
     *
     * @return true if the operation was dispatched successfully.
     */
    boolean setWifiTethering(boolean enable, WifiConfiguration netConfig);

    /**
     * Returns true if WiFi tethering is currently active.
     */
    boolean isTetheringWiFi();

    /**
     * Enables or disables regular WiFi radio.
     */
    boolean setWifiEnabled(boolean enable);

    /**
     * Enables or disables mobile data (requires privileged access on API 21+).
     */
    boolean setMobileDataEnabled(boolean enable);

    /**
     * Enables or disables Bluetooth adapter.
     */
    boolean setBluetoothEnabled(boolean enable);

    /**
     * Human-readable backend name for logging and diagnostics.
     */
    String getName();
}
