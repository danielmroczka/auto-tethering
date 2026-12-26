package com.labs.dm.auto_tethering.service;

import android.app.ActivityManager;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.TrafficStats;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.preference.PreferenceManager;
import android.widget.Toast;

import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackendFactory;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Set;

import static android.os.BatteryManager.BATTERY_PLUGGED_USB;
import static android.os.SystemClock.currentThreadTimeMillis;

/**
 * Helper class responsible for communication with WIFI and mobile services
 * <p/>
 * Created by Daniel Mroczka on 2015-10-26.
 */
public class ServiceHelper {

    private final Context context;
    private final WifiManager wifiManager;
    private static final String TAG = "ServiceHelper";
    private static final int TIMEOUT = 5000;

    public ServiceHelper(Context context) {
        this.context = context;
        this.wifiManager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    /**
     * Returns true if currently Wi-Fi tethering is enabled.
     *
     * @return
     */
    public boolean isTetheringWiFi() {
        return getBackend().isTetheringWiFi();
    }

    private TetheringBackend getBackend() {
        return TetheringBackendFactory.create(context);
    }

    /**
     * Returns true if device is connected to usb or charger
     *
     * @return
     */
    public boolean isPluggedToPower() {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, ifilter);
        int chargePlug = batteryStatus != null ? batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) : 0;
        return chargePlug == BATTERY_PLUGGED_USB || chargePlug == BatteryManager.BATTERY_PLUGGED_AC;
    }

    public float batteryLevel() {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, ifilter);
        int level = batteryStatus != null ? batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) : 0;
        int scale = batteryStatus != null ? batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1) : 0;
        return scale != 0 ? level / (float) scale : 0;
    }

    /**
     * Returns declared portable Wi-Fi hotspot network SSID.
     *
     * @return network SSID
     */
    public String getTetheringSSID() {
        WifiConfiguration cfg = getWifiApConfiguration();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getString("default.wifi.network", cfg != null ? cfg.SSID : "");
    }

    /**
     * Returns true if internet connection provided by mobile is currently active.
     *
     * @return
     */
    public boolean isConnectedToInternetThroughMobile() {
        return isConnectedToInternetThroughNetworkType(ConnectivityManager.TYPE_MOBILE);
    }

    public boolean isConnectedToInternetThroughWiFi() {
        return isConnectedToInternetThroughNetworkType(ConnectivityManager.TYPE_WIFI);
    }

    private boolean isConnectedToInternetThroughNetworkType(int networkType) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info = cm != null ? cm.getNetworkInfo(networkType) : null;
        return info != null && info.isConnected();
    }

    public boolean isConnectedtToInternet() {
        return isConnectedToInternetThroughMobile() || isConnectedToInternetThroughWiFi();
    }

    /**
     * Returns true if internet connection provided by mobile is currently active or connecting
     *
     * @return
     */
    public boolean isConnectedOrConnectingToInternet() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm.getNetworkInfo(ConnectivityManager.TYPE_MOBILE).isConnectedOrConnecting();
    }

    /**
     * Changing Wifi Tethering state
     *
     * @param enable
     */
    public void setWifiTethering(boolean enable, WifiConfiguration netConfig) {
        TetheringBackend backend = getBackend();
        MyLog.i(TAG, "setWifiTethering(" + enable + ") via " + backend.getName());
        backend.setWifiTethering(enable, netConfig);
    }

    /**
     * Connecting to internet through mobile phone.
     * Uses Shizuku on Android 5.0+ when available; legacy reflection on Android < 5.0.
     *
     * @param enabled
     */
    public void setMobileDataEnabled(boolean enabled) {
        getBackend().setMobileDataEnabled(enabled);
    }

    private WifiConfiguration getWifiApConfiguration() {
        final Method method = getWifiManagerMethod("getWifiApConfiguration", wifiManager);
        if (method != null) {
            try {
                return (WifiConfiguration) method.invoke(wifiManager);
            } catch (Exception e) {
                MyLog.e(TAG, e, false);
            }
        }
        return null;
    }

    private Method getWifiManagerMethod(final String methodName, final WifiManager wifiManager) {
        final Method[] methods = wifiManager.getClass().getDeclaredMethods();
        for (Method method : methods) {
            if (method.getName().equals(methodName)) {
                return method;
            }
        }
        return null;
    }

    @Deprecated
    public void usbTethering(boolean value) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        MyLog.d(TAG, "test enable usb tethering");
        String[] available = null;
        int code = -1;
        Method[] wmMethods = cm.getClass().getDeclaredMethods();

        for (Method method : wmMethods) {
            if (method.getName().equals("getTetherableIfaces")) {

                try {
                    available = (String[]) method.invoke(cm);
                } catch (IllegalAccessException e) {
                    MyLog.e("USB Tethering", e);
                    return;
                } catch (InvocationTargetException e) {
                    MyLog.e("USB Tethering", e);
                    return;
                }
                break;
            }
        }

        for (Method method : wmMethods) {
            if (method.getName().equals("tether")) {
                try {
                    code = (Integer) method.invoke(cm, available != null ? available[0] : null);
                } catch (IllegalAccessException e) {
                    MyLog.e("USB Tethering", e);
                    return;
                } catch (InvocationTargetException e) {
                    MyLog.e("USB Tethering", e);
                    return;
                }
                break;
            }
        }

        MyLog.d(TAG, code == 0 ? "Enable usb tethering successfully!" : "Enable usb tethering failed!");
    }

    public static long getDataUsage() {
        long rx = TrafficStats.getMobileRxBytes() != TrafficStats.UNSUPPORTED ? TrafficStats.getMobileRxBytes() : 0;
        long tx = TrafficStats.getMobileTxBytes() != TrafficStats.UNSUPPORTED ? TrafficStats.getMobileTxBytes() : 0;
        return rx + tx;
    }

    /**
     * Checks if service is running
     *
     * @param serviceClass
     * @return
     */
    public boolean isServiceRunning(Class<? extends Service> serviceClass) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (serviceClass.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }

    public boolean isBluetoothActive() {
        return BluetoothAdapter.getDefaultAdapter() != null && BluetoothAdapter.getDefaultAdapter().isEnabled();
    }

    public void setBluetoothStatus(boolean bluetoothStatus) {
        getBackend().setBluetoothEnabled(bluetoothStatus);
    }

    private void setBlockingBluetoothStatus(boolean bluetoothStatus) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        setBluetoothStatus(bluetoothStatus);
        long time = currentThreadTimeMillis();
        while (adapter.isEnabled() != bluetoothStatus && currentThreadTimeMillis() - time < TIMEOUT) {
            // NO-OP
        }
    }

    /**
     * Retrieving bonded devices requires switched on Bluetooth connection.
     * In case if BT connection is not active it will turn on read all bonded devices and then restore to initial state.
     *
     * @return
     */
    public Set<BluetoothDevice> getBondedDevices(boolean keepConnected) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        boolean state = adapter.isEnabled();
        if (!state) {
            setBlockingBluetoothStatus(true);
        }
        Set<BluetoothDevice> pairedDevices = adapter.getBondedDevices();
        if (!state && !keepConnected) {
            adapter.disable();
        }
        return pairedDevices;
    }

    public void enableWifi() {
        getBackend().setWifiEnabled(true);
    }

    public boolean isWifiEnabled() {
        return wifiManager.isWifiEnabled();
    }

    public void registerReceiver(BroadcastReceiver receiver, String... actions) {
        IntentFilter filter = new IntentFilter();
        for (String action : actions) {
            filter.addAction(action);
        }
        context.registerReceiver(receiver, filter);
    }
}
