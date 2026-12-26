package com.labs.dm.auto_tethering.service.tethering;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.Utils;
import com.labs.dm.auto_tethering.service.oreo.OnStartTetheringCallback;
import com.labs.dm.auto_tethering.service.oreo.OreoWiFiManager;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Legacy reflection-based backend for Android 7.0 - 10 (API 24-29).
 */
public class LegacyTetheringBackend implements TetheringBackend {

    private static final String TAG = "LegacyTetheringBackend";
    private final Context context;
    private final WifiManager wifiManager;

    public LegacyTetheringBackend(Context context) {
        this.context = context.getApplicationContext();
        this.wifiManager = (WifiManager) this.context.getSystemService(Context.WIFI_SERVICE);
    }

    @Override
    public boolean setWifiTethering(boolean enable, WifiConfiguration netConfig) {
        if (enable && wifiManager != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            setWifiEnabled(false);
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (wifiManager == null) {
                return false;
            }
            Method[] methods = wifiManager.getClass().getDeclaredMethods();
            for (Method method : methods) {
                if (method.getName().equals("setWifiApEnabled")) {
                    try {
                        MyLog.i(TAG, "setWifiTethering to " + enable);
                        Object result = method.invoke(wifiManager, netConfig, enable);
                        return !(result instanceof Boolean) || (Boolean) result;
                    } catch (Exception ex) {
                        MyLog.e(TAG, "Switch on tethering", ex);
                        Utils.showToast(context, ex.getMessage());
                        return false;
                    }
                }
            }
            return false;
        } else {
            OreoWiFiManager oreoWifiManager = new OreoWiFiManager(context);
            OnStartTetheringCallback callback = new OnStartTetheringCallback() {
                @Override
                public void onTetheringStarted() {
                    Utils.showToast(context, "Tethering ON");
                }

                @Override
                public void onTetheringFailed() {
                    Utils.showToast(context, "Tethering failed");
                }
            };
            if (enable) {
                return oreoWifiManager.startTethering(callback, new Handler(Looper.getMainLooper()));
            } else {
                return oreoWifiManager.stopTethering();
            }
        }
    }

    @Override
    public boolean isTetheringWiFi() {
        if (wifiManager == null) {
            return false;
        }
        try {
            final Method method = wifiManager.getClass().getDeclaredMethod("isWifiApEnabled");
            method.setAccessible(true);
            return Boolean.TRUE.equals(method.invoke(wifiManager));
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException | SecurityException ex) {
            MyLog.e(TAG, ex);
        }
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean setWifiEnabled(boolean enable) {
        return wifiManager != null && wifiManager.setWifiEnabled(enable);
    }

    @Override
    public boolean setMobileDataEnabled(boolean enable) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            MyLog.e(TAG, "Unimplemented setMobileDataEnabled on Android 5.0+ without Shizuku!");
            return false;
        }
        final ConnectivityManager conman = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (conman == null) {
            return false;
        }
        try {
            final Class<?> conmanClass = Class.forName(conman.getClass().getName());
            final Field iConnectivityManagerField = conmanClass.getDeclaredField("mService");
            iConnectivityManagerField.setAccessible(true);
            final Object iConnectivityManager = iConnectivityManagerField.get(conman);
            final Class<?> iConnectivityManagerClass = Class.forName(iConnectivityManager.getClass().getName());
            final Method setMobileDataEnabledMethod = iConnectivityManagerClass.getDeclaredMethod("setMobileDataEnabled", Boolean.TYPE);
            setMobileDataEnabledMethod.setAccessible(true);
            setMobileDataEnabledMethod.invoke(iConnectivityManager, enable);
            return true;
        } catch (Exception e) {
            MyLog.e(TAG, "Changing mobile connection state", e);
            return false;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean setBluetoothEnabled(boolean enable) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            return false;
        }
        if (enable && !adapter.isEnabled()) {
            return adapter.enable();
        } else if (!enable && adapter.isEnabled()) {
            return adapter.disable();
        }
        return true;
    }

    @Override
    public String getName() {
        return "Legacy";
    }
}
