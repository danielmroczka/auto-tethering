package com.labs.dm.auto_tethering.service.tethering;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.WifiConfiguration;

import com.labs.dm.auto_tethering.MyLog;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/**
 * Rootless privileged backend using Shizuku (ADB shell UID 2000) for Android 11-15+.
 */
public class ShizukuTetheringBackend implements TetheringBackend {

    private static final String TAG = "ShizukuTetheringBackend";
    private final TetheringBackend fallback;

    public ShizukuTetheringBackend(Context context) {
        this.fallback = new LegacyTetheringBackend(context);
    }

    public static boolean isAvailable() {
        try {
            return Shizuku.pingBinder()
                    && !Shizuku.isPreV11()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            MyLog.w(TAG, "Shizuku check failed: " + t.getMessage());
            return false;
        }
    }

    @Override
    public boolean setWifiTethering(boolean enable, WifiConfiguration netConfig) {
        if (!isAvailable()) {
            return false;
        }
        if (enable) {
            setWifiEnabled(false);
        }
        // Android 11+ shell syntax: cmd wifi start-softap <ssid> (open|wpa2|wpa3|wpa3_transition) [<passphrase>]
        String[] cmd;
        if (enable) {
            String ssid = (netConfig != null && netConfig.SSID != null && !netConfig.SSID.isEmpty())
                    ? netConfig.SSID
                    : "AutoTethering";
            String key = (netConfig != null && netConfig.preSharedKey != null) ? netConfig.preSharedKey : "";
            if (!key.isEmpty()) {
                cmd = new String[]{"cmd", "wifi", "start-softap", ssid, "wpa2", key};
            } else {
                cmd = new String[]{"cmd", "wifi", "start-softap", ssid, "open"};
            }
        } else {
            cmd = new String[]{"cmd", "wifi", "stop-softap"};
        }
        if (runShellCommand(cmd) != null) {
            MyLog.i(TAG, "WiFi tethering set to " + enable + " via Shizuku");
            return true;
        }
        return false;
    }

    @Override
    public boolean isTetheringWiFi() {
        if (isAvailable()) {
            String output = runShellCommand(new String[]{"cmd", "wifi", "status"});
            if (output != null) {
                return output.contains("SoftApState: enabled")
                        || output.contains("WifiApState: enabled")
                        || output.contains("AP enabled");
            }
        }
        return fallback.isTetheringWiFi();
    }

    @Override
    public boolean setWifiEnabled(boolean enable) {
        if (!isAvailable()) {
            return false;
        }
        return runShellCommand(new String[]{"svc", "wifi", enable ? "enable" : "disable"}) != null;
    }

    @Override
    public boolean setMobileDataEnabled(boolean enable) {
        if (!isAvailable()) {
            return false;
        }
        return runShellCommand(new String[]{"svc", "data", enable ? "enable" : "disable"}) != null;
    }

    @Override
    public boolean setBluetoothEnabled(boolean enable) {
        if (!isAvailable()) {
            return false;
        }
        return runShellCommand(new String[]{"svc", "bluetooth", enable ? "enable" : "disable"}) != null;
    }

    @Override
    public String getName() {
        return "Shizuku";
    }

    /**
     * Executes a shell command through Shizuku's process runner without requiring root.
     */
    private String runShellCommand(String[] command) {
        try {
            Method newProcess = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            newProcess.setAccessible(true);
            Process process = (Process) newProcess.invoke(null, command, null, null);
            if (process == null) {
                return null;
            }
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }
            int exitCode = process.waitFor();
            if (exitCode == 0) {
                return output.toString();
            }
            MyLog.w(TAG, "Command exited with code " + exitCode + ": " + String.join(" ", command));
        } catch (Throwable t) {
            MyLog.e(TAG, "Shizuku command failed: " + t.getMessage());
        }
        return null;
    }
}
