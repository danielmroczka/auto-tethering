package com.labs.dm.auto_tethering.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiConfiguration;
import android.os.BatteryManager;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.telephony.TelephonyManager;

import com.labs.dm.auto_tethering.AppProperties;
import com.labs.dm.auto_tethering.TetherIntents;
import com.labs.dm.auto_tethering.db.CellGroup;
import com.labs.dm.auto_tethering.db.Cellular;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.DBManager;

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
import org.robolectric.shadows.ShadowTelephonyManager;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies that meeting each Source of Activation condition actually changes
 * the WiFi tethering state on Android 7.0 - 10 (API 24-29).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class TetheringActivationStateTest {

    private Context context;
    private SharedPreferences prefs;
    private ServiceController<TetheringService> controller;
    private TetheringService service;
    private BroadcastReceiver receiver;
    private FakeServiceHelper fakeHelper;

    /**
     * Stateful fake ServiceHelper that simulates actual WiFi hotspot state transitions.
     */
    private static class FakeServiceHelper extends ServiceHelper {
        boolean tethering;
        boolean wifiConnected;
        boolean wifiEnabled;
        boolean mobileConnected;
        boolean pluggedToPower;
        float battery = 1.0f;
        boolean failNextTether;
        int enableCalls;
        int disableCalls;

        FakeServiceHelper(Context context) {
            super(context);
        }

        @Override
        public boolean isTetheringWiFi() {
            return tethering;
        }

        @Override
        public boolean setWifiTethering(boolean enable, WifiConfiguration netConfig) {
            if (failNextTether) {
                failNextTether = false;
                return false;
            }
            if (enable) {
                enableCalls++;
            } else {
                disableCalls++;
            }
            this.tethering = enable;
            return true;
        }

        @Override
        public boolean isConnectedToInternetThroughWiFi() {
            return wifiConnected;
        }

        @Override
        public boolean isWifiEnabled() {
            return wifiEnabled;
        }

        @Override
        public boolean isConnectedToInternetThroughMobile() {
            return mobileConnected;
        }

        @Override
        public boolean isPluggedToPower() {
            return pluggedToPower;
        }

        @Override
        public float batteryLevel() {
            return battery;
        }

        @Override
        public void enableWifi() {
            wifiEnabled = true;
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
        ShadowTelephonyManager shadowTm = Shadows.shadowOf(tm);
        shadowTm.setNetworkOperator("26001");

        controller = Robolectric.buildService(TetheringService.class).create();
        service = controller.get();
        fakeHelper = new FakeServiceHelper(context);
        service.setServiceHelper(fakeHelper);
        receiver = service.getServiceReceiver();
    }

    @After
    public void tearDown() {
        controller.destroy();
        DBManager.resetInstance();
    }

    private void dispatch(String action) {
        receiver.onReceive(context, new Intent(action));
    }

    private void dispatchWithName(String action, String deviceName) {
        Intent intent = new Intent(action);
        intent.putExtra("name", deviceName);
        receiver.onReceive(context, intent);
    }

    private void finishTetherTransition(boolean targetState) {
        dispatch(targetState ? TetherIntents.EVENT_TETHER_ON : TetherIntents.EVENT_TETHER_OFF);
    }

    @Test
    public void usbConnectedAndDisconnectedToggleTethering() {
        prefs.edit()
                .putBoolean("usb.activate.on.connect", true)
                .putBoolean("usb.deactivate.on.disconnect", true)
                .commit();

        assertFalse(fakeHelper.isTetheringWiFi());

        dispatch(TetherIntents.USB_ON);
        assertTrue("USB_ON should enable WiFi tethering", fakeHelper.isTetheringWiFi());
        assertEquals(1, fakeHelper.enableCalls);

        finishTetherTransition(true);
        dispatch(TetherIntents.USB_OFF);
        assertFalse("USB_OFF should disable WiFi tethering", fakeHelper.isTetheringWiFi());
        assertEquals(1, fakeHelper.disableCalls);
    }

    @Test
    public void bluetoothConnectedAndDisconnectedToggleTethering() {
        assertFalse(fakeHelper.isTetheringWiFi());

        dispatchWithName(TetherIntents.BT_CONNECTED, "Car Audio");
        assertTrue("BT_CONNECTED should enable WiFi tethering", fakeHelper.isTetheringWiFi());

        finishTetherTransition(true);
        dispatchWithName(TetherIntents.BT_DISCONNECTED, "Car Audio");
        assertFalse("BT_DISCONNECTED should disable WiFi tethering", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void manualTetheringNotificationActionCyclesState() {
        assertFalse(fakeHelper.isTetheringWiFi());

        // First tap: force ON
        dispatch(TetherIntents.TETHERING);
        assertTrue("First TETHERING tap should turn hotspot ON", fakeHelper.isTetheringWiFi());
        finishTetherTransition(true);

        // Second tap: force OFF
        dispatch(TetherIntents.TETHERING);
        assertFalse("Second TETHERING tap should turn hotspot OFF", fakeHelper.isTetheringWiFi());
        finishTetherTransition(false);

        // Third tap: back to Service ON mode (forceOff cleared)
        dispatch(TetherIntents.TETHERING);
        assertFalse(service.isForceOff());
    }

    @Test
    public void widgetActionTogglesTetheringOnAndOff() {
        assertFalse(fakeHelper.isTetheringWiFi());

        dispatch(TetherIntents.WIDGET);
        assertTrue("WIDGET should enable WiFi tethering when currently OFF", fakeHelper.isTetheringWiFi());

        finishTetherTransition(true);
        dispatch(TetherIntents.WIDGET);
        assertFalse("WIDGET should disable WiFi tethering when currently ON", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void widgetActionHandlesMissingExtrasWithoutCrash() {
        receiver.onReceive(context, new Intent(TetherIntents.WIDGET));
        assertTrue(fakeHelper.isTetheringWiFi());
    }

    @Test
    public void temperatureOverheatDisablesAndCooldownRestoresTethering() {
        fakeHelper.tethering = true;

        dispatch(TetherIntents.TEMPERATURE_ABOVE_LIMIT);
        assertFalse("Overheat should turn WiFi tethering OFF", fakeHelper.isTetheringWiFi());

        finishTetherTransition(false);
        dispatch(TetherIntents.TEMPERATURE_BELOW_LIMIT);
        assertTrue("Cooldown should restore WiFi tethering ON", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void dataUsageLimitExceededDisablesTethering() {
        fakeHelper.tethering = true;

        service.invokeExecute(ServiceAction.DATA_USAGE_EXCEED_LIMIT);
        assertFalse("Exceeding data usage limit should turn tethering OFF", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void onServiceEnablesAndDisablesTetheringAccordingToPreference() {
        // Turn ON when activate.tethering is true
        prefs.edit().putBoolean(AppProperties.ACTIVATE_TETHERING, true).commit();
        fakeHelper.tethering = false;

        service.invokeOnService();
        assertTrue("onService should enable tethering when ACTIVATE_TETHERING is true", fakeHelper.isTetheringWiFi());

        finishTetherTransition(true);

        // Regression test: previously called INTERNET_OFF instead of TETHER_OFF!
        prefs.edit().putBoolean(AppProperties.ACTIVATE_TETHERING, false).commit();
        service.invokeOnService();
        assertFalse("onService should disable tethering when ACTIVATE_TETHERING is false", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void cellularActivationAndDeactivationGroupsToggleTethering() {
        DBManager db = DBManager.getInstance(context);
        long actGroupId = db.addOrUpdateCellGroup(new CellGroup("Home", "A", CellGroup.STATUS.ENABLED.getValue()));
        long deactGroupId = db.addOrUpdateCellGroup(new CellGroup("Work", "D", CellGroup.STATUS.ENABLED.getValue()));

        // Default cell returned by Robolectric ShadowTelephonyManager (mcc=260, mnc=1, lac=0, cid=0)
        Cellular actCell = new Cellular(260, 1, 0, 0, 0, 0, 0, (int) actGroupId);
        db.addOrUpdateCellular(actCell);

        fakeHelper.tethering = false;
        service.invokeCheckCellular();
        assertTrue("Cell in activation group should enable WiFi tethering", fakeHelper.isTetheringWiFi());

        finishTetherTransition(true);
        db.removeCellGroup((int) actGroupId);

        Cellular deactCell = new Cellular(260, 1, 0, 0, 0, 0, 0, (int) deactGroupId);
        db.addOrUpdateCellular(deactCell);
        service.invokeCheckCellular();
        assertFalse("Cell in deactivation group should disable WiFi tethering", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void forceOffBlocksUsbAndBluetoothActivation() {
        prefs.edit().putBoolean("usb.activate.on.connect", true).commit();

        // Force ON then Force OFF
        dispatch(TetherIntents.TETHERING);
        finishTetherTransition(true);
        dispatch(TetherIntents.TETHERING);
        finishTetherTransition(false);
        assertTrue(service.isForceOff());

        dispatch(TetherIntents.USB_ON);
        assertFalse("forceOff must block USB_ON activation", fakeHelper.isTetheringWiFi());

        dispatchWithName(TetherIntents.BT_CONNECTED, "Car Audio");
        assertFalse("forceOff must block BT_CONNECTED activation", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void wifiConnectedBlocksTetheringWhenConfigured() {
        prefs.edit()
                .putBoolean("wifi.connected.block.tethering", true)
                .putBoolean("usb.activate.on.connect", true)
                .commit();
        fakeHelper.wifiConnected = true;

        dispatch(TetherIntents.USB_ON);
        assertFalse("Active WiFi connection should block tethering when enabled", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void airplaneModeBlocksTetheringActivation() {
        prefs.edit().putBoolean("usb.activate.on.connect", true).commit();
        Settings.Global.putInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 1);

        dispatch(TetherIntents.USB_ON);
        assertFalse("Airplane mode must block tethering activation", fakeHelper.isTetheringWiFi());
    }

    @Test
    public void failedTetherAttemptAndFailedEventClearProcessingLock() {
        prefs.edit().putBoolean("usb.activate.on.connect", true).commit();
        fakeHelper.failNextTether = true;

        dispatch(TetherIntents.USB_ON);
        assertFalse(fakeHelper.isTetheringWiFi());
        assertFalse("Failed setWifiTethering must clear processing lock", service.isTetheringProcessing());

        // Now next attempt must succeed!
        dispatch(TetherIntents.USB_ON);
        assertTrue("Subsequent activation must succeed after failure", fakeHelper.isTetheringWiFi());
        assertTrue(service.isTetheringProcessing());

        // Simulate WIFI_AP_STATE_FAILED clearing the lock
        dispatch(TetherIntents.EVENT_TETHER_FAILED);
        assertFalse("EVENT_TETHER_FAILED must clear processing lock", service.isTetheringProcessing());
    }

    @Test
    public void batteryChangedHandlesZeroScaleAndInvalidPreferenceSafely() {
        prefs.edit()
                .putBoolean("usb.off.battery.lvl", true)
                .putString("usb.off.battery.lvl.value", "not-a-number")
                .commit();

        Intent battery = new Intent(Intent.ACTION_BATTERY_CHANGED);
        battery.putExtra(BatteryManager.EXTRA_LEVEL, 50);
        battery.putExtra(BatteryManager.EXTRA_SCALE, 0);
        receiver.onReceive(context, battery);
        // Should not throw ArithmeticException or NumberFormatException
    }

    @Test
    public void evaluateScheduleSupportsSameDayWindow() {
        // Every day mask (0x7F), off at 08:00, on at 18:00
        Cron cron = new Cron(8, 0, 18, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        List<Cron> crons = Collections.singletonList(cron);

        assertEquals(TetheringService.ScheduleResult.NONE,
                TetheringService.evaluateSchedule(crons, timeAt(7, 30, 0), 5));
        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(crons, timeAt(8, 0, 0), 5));
        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(crons, timeAt(12, 0, 0), 5));
        assertEquals(TetheringService.ScheduleResult.ON,
                TetheringService.evaluateSchedule(crons, timeAt(18, 0, 2), 5));
        assertEquals(TetheringService.ScheduleResult.NONE,
                TetheringService.evaluateSchedule(crons, timeAt(18, 5, 0), 5));
    }

    @Test
    public void evaluateScheduleSupportsOvernightWindow() {
        // Every day mask (0x7F), off at 23:00, on at 07:00
        Cron cron = new Cron(23, 0, 7, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        List<Cron> crons = Collections.singletonList(cron);

        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(crons, timeAt(23, 30, 0), 5));
        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(crons, timeAt(2, 0, 0), 5));
        assertEquals(TetheringService.ScheduleResult.ON,
                TetheringService.evaluateSchedule(crons, timeAt(7, 0, 3), 5));
        assertEquals(TetheringService.ScheduleResult.NONE,
                TetheringService.evaluateSchedule(crons, timeAt(12, 0, 0), 5));
    }

    @Test
    public void evaluateScheduleSupportsOneShotAndDisabledRules() {
        Cron onlyOn = new Cron(-1, -1, 9, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        Cron onlyOff = new Cron(22, 0, -1, -1, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        Cron disabled = new Cron(10, 0, 12, 0, 0x7F, Cron.STATUS.SCHED_OFF_DISABLED.getValue());

        assertEquals(TetheringService.ScheduleResult.ON,
                TetheringService.evaluateSchedule(Collections.singletonList(onlyOn), timeAt(9, 0, 1), 5));
        assertEquals(TetheringService.ScheduleResult.OFF,
                TetheringService.evaluateSchedule(Collections.singletonList(onlyOff), timeAt(22, 0, 2), 5));
        assertEquals(TetheringService.ScheduleResult.NONE,
                TetheringService.evaluateSchedule(Arrays.asList(disabled), timeAt(11, 0, 0), 5));
    }

    private Calendar timeAt(int hour, int minute, int second) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, second);
        cal.set(Calendar.MILLISECOND, 0);
        return cal;
    }
}
