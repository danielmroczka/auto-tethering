package com.labs.dm.auto_tethering.service;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiConfiguration;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.telephony.TelephonyManager;

import com.labs.dm.auto_tethering.TetherIntents;
import com.labs.dm.auto_tethering.Utils;
import com.labs.dm.auto_tethering.db.CellGroup;
import com.labs.dm.auto_tethering.db.Cellular;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.service.tethering.LegacyTetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackendFactory;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;

import java.util.Calendar;
import java.util.Collections;

import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Cross-API activation matrix verifying every core Source of Activation across
 * Android 7.0 (API 24), 8.0 (API 26), 9.0 (API 28), and 10.0 (API 29).
 */
@RunWith(RobolectricTestRunner.class)
public class MultiApiActivationMatrixTest {

    private Context context;
    private SharedPreferences prefs;
    private ServiceController<TetheringService> controller;
    private TetheringService service;
    private BroadcastReceiver receiver;
    private StatefulHelper helper;

    private static class StatefulHelper extends ServiceHelper {
        boolean tethering;

        StatefulHelper(Context context) {
            super(context);
        }

        @Override
        public boolean isTetheringWiFi() {
            return tethering;
        }

        @Override
        public boolean setWifiTethering(boolean enable, WifiConfiguration netConfig) {
            tethering = enable;
            return true;
        }

        @Override
        public boolean isConnectedToInternetThroughWiFi() {
            return false;
        }

        @Override
        public boolean isConnectedToInternetThroughMobile() {
            return false;
        }

        @Override
        public boolean isWifiEnabled() {
            return false;
        }

        @Override
        public boolean isPluggedToPower() {
            return false;
        }

        @Override
        public float batteryLevel() {
            return 0.8f;
        }

        @Override
        public void enableWifi() {
        }
    }

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear().commit();
        Settings.Global.putInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0);
        DBManager.resetInstance();
        DBManager.getInstance(context).removeAllData();

        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        Shadows.shadowOf(tm).setNetworkOperator("26001");

        controller = Robolectric.buildService(TetheringService.class).create();
        service = controller.get();
        helper = new StatefulHelper(context);
        service.setServiceHelper(helper);
        receiver = service.getServiceReceiver();
    }

    @After
    public void tearDown() {
        controller.destroy();
        DBManager.resetInstance();
    }

    private void send(String action) {
        receiver.onReceive(context, new Intent(action));
    }

    @Test
    @Config(sdk = 24)
    public void verifiesApi24LegacyAndFullActivationFlow() {
        assertFullMatrix(24);
    }

    @Test
    @Config(sdk = 26)
    public void verifiesApi26LegacyAndFullActivationFlow() {
        assertFullMatrix(26);
    }

    @Test
    @Config(sdk = 28)
    public void verifiesApi28LegacyAndFullActivationFlow() {
        assertFullMatrix(28);
    }

    @Test
    @Config(sdk = 29)
    public void verifiesApi29LegacyAndFullActivationFlow() {
        assertFullMatrix(29);
        assertEquals("connectedClients must return 0 on API 29", 0, Utils.connectedClients());
    }

    private void assertFullMatrix(int expectedSdk) {
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, instanceOf(LegacyTetheringBackend.class));

        int piFlags = Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        assertTrue((piFlags & PendingIntent.FLAG_IMMUTABLE) != 0);

        // USB ON -> OFF
        prefs.edit()
                .putBoolean("usb.activate.on.connect", true)
                .putBoolean("usb.deactivate.on.disconnect", true)
                .commit();
        send(TetherIntents.USB_ON);
        assertTrue("USB_ON must enable tethering on API " + expectedSdk, helper.tethering);
        send(TetherIntents.EVENT_TETHER_ON);
        send(TetherIntents.USB_OFF);
        assertFalse("USB_OFF must disable tethering on API " + expectedSdk, helper.tethering);
        send(TetherIntents.EVENT_TETHER_OFF);

        // BT CONNECTED -> DISCONNECTED
        Intent btOn = new Intent(TetherIntents.BT_CONNECTED);
        btOn.putExtra("name", "TestBT");
        receiver.onReceive(context, btOn);
        assertTrue("BT_CONNECTED must enable tethering on API " + expectedSdk, helper.tethering);
        send(TetherIntents.EVENT_TETHER_ON);
        Intent btOff = new Intent(TetherIntents.BT_DISCONNECTED);
        btOff.putExtra("name", "TestBT");
        receiver.onReceive(context, btOff);
        assertFalse("BT_DISCONNECTED must disable tethering on API " + expectedSdk, helper.tethering);
        send(TetherIntents.EVENT_TETHER_OFF);

        // Cellular activation -> OFF via data limit
        DBManager db = DBManager.getInstance(context);
        long actId = db.addOrUpdateCellGroup(new CellGroup("A", "A", CellGroup.STATUS.ENABLED.getValue()));
        db.addOrUpdateCellular(new Cellular(260, 1, 0, 0, 0, 0, 0, (int) actId));
        service.invokeCheckCellular();
        assertTrue("Cellular activation must enable tethering on API " + expectedSdk, helper.tethering);
        send(TetherIntents.EVENT_TETHER_ON);

        // Overnight schedule check
        Cron overnight = new Cron(23, 0, 7, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        Calendar lateNight = Calendar.getInstance();
        lateNight.set(Calendar.DAY_OF_WEEK, Calendar.TUESDAY);
        lateNight.set(Calendar.HOUR_OF_DAY, 1);
        lateNight.set(Calendar.MINUTE, 15);
        lateNight.set(Calendar.SECOND, 0);
        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(Collections.singletonList(overnight), lateNight, 5));

        // Data limit exceeded -> OFF
        service.invokeExecute(ServiceAction.DATA_USAGE_EXCEED_LIMIT);
        assertFalse("Data limit must disable tethering on API " + expectedSdk, helper.tethering);
    }
}
