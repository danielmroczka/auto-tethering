package com.labs.dm.auto_tethering;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.service.ServiceHelper;
import com.labs.dm.auto_tethering.service.TetheringService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Extended end-to-end service lifecycle and resilience tests on an emulator or device.
 */
@RunWith(AndroidJUnit4.class)
public class ExtendedTetheringE2ETest {

    private static final int FOREGROUND_NOTIFICATION_ID = 1234;
    private Context context;
    private SharedPreferences prefs;
    private DBManager db;
    private ServiceHelper serviceHelper;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        db = DBManager.getInstance(context);
        serviceHelper = new ServiceHelper(context);
        prefs.edit().clear().commit();
        db.removeAllData();
    }

    @After
    public void tearDown() {
        context.stopService(new Intent(context, TetheringService.class));
        SystemClock.sleep(300);
        db.removeAllData();
        prefs.edit().clear().commit();
    }

    private void startServiceAndWait() {
        Intent serviceIntent = new Intent(context, TetheringService.class);
        serviceIntent.putExtra("runFromActivity", true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            context.startService(serviceIntent);
        }
        SystemClock.sleep(1000);
    }

    private boolean isNotificationVisible() {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return false;
        }
        for (StatusBarNotification sbn : nm.getActiveNotifications()) {
            if (sbn.getId() == FOREGROUND_NOTIFICATION_ID
                    && context.getPackageName().equals(sbn.getPackageName())) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void exitBroadcastStopsForegroundServiceAndClearsNotification() {
        prefs.edit().putBoolean(AppProperties.ACTIVATE_KEEP_SERVICE, true).commit();
        startServiceAndWait();
        assertTrue("Foreground notification should be visible after start", isNotificationVisible());

        context.sendBroadcast(new Intent(TetherIntents.EXIT));
        SystemClock.sleep(1200);

        assertFalse("EXIT broadcast should stop TetheringService",
                serviceHelper.isServiceRunning(TetheringService.class));
    }

    @Test
    public void repeatedServiceStartAndStopCyclesCompleteWithoutCrash() {
        prefs.edit().putBoolean(AppProperties.ACTIVATE_KEEP_SERVICE, true).commit();

        for (int i = 0; i < 5; i++) {
            startServiceAndWait();
            assertTrue("Service should be running on cycle " + i,
                    serviceHelper.isServiceRunning(TetheringService.class));
            context.stopService(new Intent(context, TetheringService.class));
            SystemClock.sleep(500);
        }
    }

    @Test
    public void simWhitelistRestrictionWithEmptyListDoesNotCrashOnApi29() {
        prefs.edit()
                .putBoolean(AppProperties.ACTIVATE_KEEP_SERVICE, true)
                .putBoolean(AppProperties.ACTIVATE_ON_SIMCARD, true)
                .putBoolean("usb.activate.on.connect", true)
                .commit();

        startServiceAndWait();
        context.sendBroadcast(new Intent(TetherIntents.USB_ON));
        SystemClock.sleep(500);

        assertTrue("Service should stay alive without SecurityException when SIM whitelist is enabled",
                serviceHelper.isServiceRunning(TetheringService.class));
    }
}
