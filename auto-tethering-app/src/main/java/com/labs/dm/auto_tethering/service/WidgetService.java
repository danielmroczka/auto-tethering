package com.labs.dm.auto_tethering.service;

import android.Manifest;
import android.app.IntentService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.TetherIntents;
import com.labs.dm.auto_tethering.Utils;

import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID;
import static android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID;

/**
 * Created by Daniel Mroczka
 */
public class WidgetService extends IntentService {

    private ServiceHelper serviceHelper;

    public WidgetService() {
        super("WidgetService");
    }

    @Override
    protected void onHandleIntent(Intent intent) {
        if (intent == null || checkPermissions()) {
            return;
        }

        boolean state = serviceHelper.isTetheringWiFi();
        MyLog.i("WidgetService", "onHandleIntent, state=" + state + ", extras=" + intent.getExtras());
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        final int widgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, INVALID_APPWIDGET_ID);

        if (!serviceHelper.isServiceRunning(TetheringService.class) && prefs.getBoolean(key(widgetId, "start.service"), false)) {
            Intent serviceIntent = new Intent(this, TetheringService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    Intent onIntent = new Intent(TetherIntents.WIDGET);
                    onIntent.putExtra("changeMobileState", prefs.getBoolean(key(widgetId, "mobile"), false));
                    sendBroadcast(onIntent);
                }
            }, 250);
        } else if (serviceHelper.isServiceRunning(TetheringService.class)) {
            Intent onIntent = new Intent(TetherIntents.WIDGET);
            onIntent.putExtra("changeMobileState", prefs.getBoolean(key(widgetId, "mobile"), false));
            sendBroadcast(onIntent);
        } else {
            changeState(state, prefs, widgetId);
        }
    }

    private boolean checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(getApplicationContext())) {
                Utils.showToast(this, "For first usage after installation please run service first to configure!");
                return true;
            }

            String[] permissionsToGrant = new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.READ_PHONE_STATE
            };

            for (String permission : permissionsToGrant) {
                if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                    Utils.showToast(this, "For first usage after installation please run service first to configure!");
                    return true;
                }
            }
        }
        return false;
    }

    private void changeState(boolean state, SharedPreferences prefs, int widgetId) {
        if (prefs.getBoolean(key(widgetId, "mobile"), false)) {
            serviceHelper.setMobileDataEnabled(!state);
        }
        if (prefs.getBoolean(key(widgetId, "tethering"), true)) {
            serviceHelper.setWifiTethering(!state, null);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        serviceHelper = new ServiceHelper(getApplicationContext());
    }

    private String key(int id, String key) {
        return "widget." + id + "." + key;
    }
}
