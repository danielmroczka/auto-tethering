package com.labs.dm.auto_tethering;

import android.app.Notification;
import android.app.NotificationManager;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.labs.dm.auto_tethering.db.Bluetooth;
import com.labs.dm.auto_tethering.db.CellGroup;
import com.labs.dm.auto_tethering.db.Cellular;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.db.SimCard;
import com.labs.dm.auto_tethering.db.WiFiTethering;
import com.labs.dm.auto_tethering.receiver.BluetoothBroadcastReceiver;
import com.labs.dm.auto_tethering.receiver.BootCompletedReceiver;
import com.labs.dm.auto_tethering.receiver.ChargeBroadcastReceiver;
import com.labs.dm.auto_tethering.receiver.NetworkConnectionReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringStateReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringWidgetProvider;
import com.labs.dm.auto_tethering.service.ServiceHelper;
import com.labs.dm.auto_tethering.service.TetheringService;
import com.labs.dm.auto_tethering.service.tethering.LegacyTetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackendFactory;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Comprehensive local end-to-end instrumented tests covering service lifecycle,
 * foreground notifications, SQLite CRUD across all tables, every Source of Activation
 * trigger, and platform safety on a real Android 7-10 device or emulator.
 *
 * Run locally:
 * ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.labs.dm.auto_tethering.TetheringScenariosE2ETest --no-daemon
 */
@RunWith(AndroidJUnit4.class)
public class TetheringScenariosE2ETest {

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

    private void startServiceAndWaitForForeground() {
        Intent serviceIntent = new Intent(context, TetheringService.class);
        serviceIntent.putExtra("runFromActivity", true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            context.startService(serviceIntent);
        }
        SystemClock.sleep(1000);
    }

    @Test
    public void serviceStartsInForegroundAndPostsPersistentNotification() {
        startServiceAndWaitForForeground();

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        assertThat(nm, is(notNullValue()));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            boolean found = false;
            for (StatusBarNotification sbn : nm.getActiveNotifications()) {
                if (sbn.getId() == FOREGROUND_NOTIFICATION_ID
                        && context.getPackageName().equals(sbn.getPackageName())) {
                    found = true;
                    assertTrue((sbn.getNotification().flags & Notification.FLAG_ONGOING_EVENT) != 0);
                    break;
                }
            }
            assertTrue("Expected ongoing foreground notification with ID " + FOREGROUND_NOTIFICATION_ID, found);
        }
    }

    @Test
    public void serviceHandlesFullSequenceOfActivationBroadcastsWithoutCrash() {
        prefs.edit()
                .putBoolean(AppProperties.ACTIVATE_KEEP_SERVICE, true)
                .putBoolean("usb.activate.on.connect", true)
                .putBoolean("usb.deactivate.on.disconnect", true)
                .putBoolean("bt.incoming.listen", true)
                .putBoolean("data.limit.on", true)
                .putString("data.limit.value", "500")
                .commit();

        startServiceAndWaitForForeground();

        // Simulate every activation source in sequence
        context.sendBroadcast(new Intent(TetherIntents.USB_ON));
        SystemClock.sleep(250);
        context.sendBroadcast(new Intent(TetherIntents.EVENT_TETHER_ON));

        Intent btConnected = new Intent(TetherIntents.BT_CONNECTED);
        btConnected.putExtra("name", "E2E-Car-BT");
        context.sendBroadcast(btConnected);
        SystemClock.sleep(250);

        context.sendBroadcast(new Intent(TetherIntents.CHANGE_CELL));
        SystemClock.sleep(250);

        context.sendBroadcast(new Intent(TetherIntents.TEMPERATURE_ABOVE_LIMIT));
        SystemClock.sleep(250);
        context.sendBroadcast(new Intent(TetherIntents.TEMPERATURE_BELOW_LIMIT));
        SystemClock.sleep(250);

        Intent btDisconnected = new Intent(TetherIntents.BT_DISCONNECTED);
        btDisconnected.putExtra("name", "E2E-Car-BT");
        context.sendBroadcast(btDisconnected);
        SystemClock.sleep(250);

        context.sendBroadcast(new Intent(TetherIntents.USB_OFF));
        SystemClock.sleep(250);
        context.sendBroadcast(new Intent(TetherIntents.EVENT_TETHER_FAILED));
        SystemClock.sleep(250);

        // Notification actions: TETHERING ON -> OFF -> Service ON
        context.sendBroadcast(new Intent(TetherIntents.TETHERING));
        SystemClock.sleep(200);
        context.sendBroadcast(new Intent(TetherIntents.TETHERING));
        SystemClock.sleep(200);
        context.sendBroadcast(new Intent(TetherIntents.TETHERING));
        SystemClock.sleep(200);

        // Widget broadcast without extras
        context.sendBroadcast(new Intent(TetherIntents.WIDGET));
        SystemClock.sleep(250);

        // Verify service is still alive and responsive after entire sequence
        assertTrue("Service should remain running during activation sequence",
                serviceHelper.isServiceRunning(TetheringService.class));
    }

    @Test
    public void bootCompletedWithZeroAndPositiveDelayWorksCleanly() {
        BootCompletedReceiver receiver = new BootCompletedReceiver();

        prefs.edit().putString("activate.on.startup.delay", "0").commit();
        receiver.onReceive(context, new Intent(Intent.ACTION_BOOT_COMPLETED));
        SystemClock.sleep(1000);

        prefs.edit().putString("activate.on.startup.delay", "30").commit();
        receiver.onReceive(context, new Intent(Intent.ACTION_BOOT_COMPLETED));
        SystemClock.sleep(300);
    }

    @Test
    public void chargeReceiverHandlesPowerConnectAndDisconnect() {
        startServiceAndWaitForForeground();
        ChargeBroadcastReceiver receiver = new ChargeBroadcastReceiver();
        receiver.onReceive(context, new Intent(Intent.ACTION_POWER_CONNECTED));
        SystemClock.sleep(250);
        receiver.onReceive(context, new Intent(Intent.ACTION_POWER_DISCONNECTED));
        SystemClock.sleep(250);
        receiver.onReceive(context, null);
    }

    @Test
    public void bluetoothReceiverHandlesAclEventsAndNullExtrasSafely() {
        prefs.edit().putBoolean("bt.incoming.listen", true).commit();
        BluetoothBroadcastReceiver receiver = new BluetoothBroadcastReceiver();
        receiver.onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_CONNECTED));
        receiver.onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_DISCONNECTED));
        receiver.onReceive(context, null);
    }

    @Test
    public void networkAndStateReceiversHandleWifiApStates() {
        NetworkConnectionReceiver ncr = new NetworkConnectionReceiver();
        TetheringStateReceiver tsr = new TetheringStateReceiver();

        for (int apState : new int[]{11, 13, 14}) {
            Intent apIntent = new Intent("android.net.wifi.WIFI_AP_STATE_CHANGED");
            apIntent.putExtra(WifiManager.EXTRA_WIFI_STATE, apState);
            ncr.onReceive(context, apIntent);
            tsr.onReceive(context, apIntent);
        }
        SystemClock.sleep(200);
    }

    @Test
    public void widgetProviderHandlesSingleClickWithoutCrash() {
        TetheringWidgetProvider provider = new TetheringWidgetProvider();
        provider.onReceive(context, new Intent("widget.click"));
        SystemClock.sleep(1000);
    }

    @Test
    public void databaseCrudWorksAcrossAllTablesWithForeignKeys() {
        // SIM card whitelist (including quote character to verify parameterized SQL)
        String ssn = "test-ssn-'quote-001";
        assertTrue(db.addSimCard(new SimCard(ssn, "123456789", 0)) > 0);
        assertTrue(db.isOnWhiteList(ssn));
        assertFalse(db.isOnWhiteList("non-existent-ssn"));
        assertEquals(1, db.removeSimCard(ssn));
        assertFalse(db.isOnWhiteList(ssn));

        // CellGroup + Cellular FK cascade
        long actGroupId = db.addOrUpdateCellGroup(new CellGroup("Home", "A", CellGroup.STATUS.ENABLED.getValue()));
        assertTrue(actGroupId > 0);
        Cellular cell = new Cellular(260, 1, 1234, 5678, 52.2297, 21.0122, 1, (int) actGroupId);
        assertTrue(db.addOrUpdateCellular(cell) > 0);
        assertEquals(1, db.readCellular((int) actGroupId).size());
        assertEquals(1, db.readCellular("A").size());
        assertEquals(1, db.removeCellGroup((int) actGroupId));
        assertTrue("Cascade delete should remove child cellular rows", db.readCellular((int) actGroupId).isEmpty());

        // Cron scheduler (overnight + same-day)
        Cron cron = new Cron(23, 0, 7, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        long cronId = db.addOrUpdateCron(cron);
        assertTrue(cronId > 0);
        assertEquals(1, db.getCrons().size());
        assertEquals(1, db.removeCron((int) cronId));

        // Bluetooth
        Bluetooth bt = new Bluetooth("CarKit", "AA:BB:CC:DD:EE:FF");
        long btId = db.addOrUpdateBluetooth(bt);
        assertTrue(btId > 0);
        assertEquals(1, db.readBluetooth().size());
        assertEquals(1, db.removeBluetooth((int) btId));

        // WiFiTethering profile
        WiFiTethering wifi = new WiFiTethering("TestHotspot", WiFiTethering.SECURITY_TYPE.WPA2PSK, "secret1234", 6, false, 1);
        long wifiId = db.addOrUpdateWiFiTethering(wifi);
        assertTrue(wifiId > 0);
        List<WiFiTethering> profiles = db.readWiFiTethering();
        assertEquals(1, profiles.size());
        assertEquals("TestHotspot", profiles.get(0).getSsid());
        assertEquals(1, db.removeWiFiTethering((int) wifiId));
    }

    @Test
    public void backendSelectionMatchesAndroidVersion() {
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, is(notNullValue()));
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            assertThat(backend, instanceOf(LegacyTetheringBackend.class));
        }
    }

    @Test
    public void utilsHelpersAreSafeOnAndroid10() {
        assertTrue(Utils.connectedClients() >= 0);
        assertThat(Utils.getCellInfo(context), is(notNullValue()));
        assertTrue(Utils.validateTime("08:30"));
        assertFalse(Utils.validateTime("25:99"));
        assertEquals("Mon, Tue", Utils.maskToDays(3));
        Utils.showToast(context, "E2E toast check");
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
}
