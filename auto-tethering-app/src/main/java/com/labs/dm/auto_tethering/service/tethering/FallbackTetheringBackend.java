package com.labs.dm.auto_tethering.service.tethering;

import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiConfiguration;
import android.provider.Settings;
import android.widget.Toast;

import com.labs.dm.auto_tethering.MyLog;

/**
 * Safe non-root fallback on Android 11+ when Shizuku is not installed, running, or permitted.
 * Opens the system tethering settings screen so the user can toggle the hotspot manually.
 */
public class FallbackTetheringBackend implements TetheringBackend {

    private static final String TAG = "FallbackTetheringBackend";
    private final Context context;
    private final LegacyTetheringBackend legacy;

    public FallbackTetheringBackend(Context context) {
        this.context = context.getApplicationContext();
        this.legacy = new LegacyTetheringBackend(this.context);
    }

    @Override
    public boolean setWifiTethering(boolean enable, WifiConfiguration netConfig) {
        MyLog.w(TAG, "Shizuku unavailable on API 30+. Opening system tethering settings.");
        try {
            Intent intent = new Intent("android.settings.TETHER_SETTINGS");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            Toast.makeText(
                    context,
                    "Enable Shizuku for automatic WiFi tethering on Android 11+ (no root required).",
                    Toast.LENGTH_LONG
            ).show();
            return true;
        } catch (Exception e) {
            MyLog.e(TAG, "Failed to open tethering settings", e);
            try {
                Intent fallbackIntent = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
                fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallbackIntent);
                return true;
            } catch (Exception ex) {
                MyLog.e(TAG, "Failed to open wireless settings", ex);
                return false;
            }
        }
    }

    @Override
    public boolean isTetheringWiFi() {
        return legacy.isTetheringWiFi();
    }

    @Override
    public boolean setWifiEnabled(boolean enable) {
        return legacy.setWifiEnabled(enable);
    }

    @Override
    public boolean setMobileDataEnabled(boolean enable) {
        return false;
    }

    @Override
    public boolean setBluetoothEnabled(boolean enable) {
        return legacy.setBluetoothEnabled(enable);
    }

    @Override
    public String getName() {
        return "Fallback (Settings)";
    }
}
