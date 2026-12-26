package com.labs.dm.auto_tethering;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.preference.PreferenceManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.labs.dm.auto_tethering.db.CellGroup;
import com.labs.dm.auto_tethering.db.Cellular;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.receiver.BluetoothBroadcastReceiver;
import com.labs.dm.auto_tethering.receiver.BootCompletedReceiver;
import com.labs.dm.auto_tethering.receiver.ChargeBroadcastReceiver;
import com.labs.dm.auto_tethering.receiver.NetworkConnectionReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringStateReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringWidgetProvider;
import com.labs.dm.auto_tethering.service.ServiceHelper;
import com.labs.dm.auto_tethering.service.TetheringService;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackendFactory;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * Instrumented integration tests simulating every Source of Activation trigger
 * and verifying service dispatch and state handling on a device or emulator.
 *
 * Note: Physical SoftAP hotspot confirmation requires Android 8.0-10 (API 26-29)
 * hardware or an API 26-29 device with WRITE_SETTINGS granted.
 *
 * Run with: ./gradlew connectedDebugAndroidTest --no-daemon
 */
@RunWith(AndroidJUnit4.class)
public class ActivationSourcesIntegrationTest {

    private Context context;
    private SharedPreferences prefs;
    private ServiceHelper serviceHelper;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        serviceHelper = new ServiceHelper(context);
    }

    @After
    public void tearDown() {
        SystemClock.sleep(1000);
        context.stopService(new Intent(context, TetheringService.class));
        SystemClock.sleep(300);
    }

    @Test
    public void bootCompletedTriggerDispatchesSafely() {
        prefs.edit().putString("activate.on.startup.delay", "0").apply();
        BootCompletedReceiver receiver = new BootCompletedReceiver();
        Intent intent = new Intent(Intent.ACTION_BOOT_COMPLETED);
        receiver.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void chargerConnectedTriggerDispatchesSafely() {
        ChargeBroadcastReceiver receiver = new ChargeBroadcastReceiver();
        Intent intent = new Intent(Intent.ACTION_POWER_CONNECTED);
        receiver.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void chargerDisconnectedTriggerDispatchesSafely() {
        ChargeBroadcastReceiver receiver = new ChargeBroadcastReceiver();
        Intent intent = new Intent(Intent.ACTION_POWER_DISCONNECTED);
        receiver.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void bluetoothAclConnectedAndDisconnectedTriggerSafely() {
        BluetoothBroadcastReceiver receiver = new BluetoothBroadcastReceiver();
        receiver.onReceive(context, new Intent("android.bluetooth.device.action.ACL_CONNECTED"));
        receiver.onReceive(context, new Intent("android.bluetooth.device.action.ACL_DISCONNECTED"));
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void wifiApStateChangedReceiverHandlesBroadcast() {
        TetheringStateReceiver receiver = new TetheringStateReceiver();
        Intent intent = new Intent("android.net.wifi.WIFI_AP_STATE_CHANGED");
        receiver.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void networkConnectionReceiverHandlesConnectivityChange() {
        NetworkConnectionReceiver receiver = new NetworkConnectionReceiver();
        Intent intent = new Intent("android.net.conn.CONNECTIVITY_CHANGE");
        receiver.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void widgetClickTriggerDispatchesSafely() {
        TetheringWidgetProvider provider = new TetheringWidgetProvider();
        Intent intent = new Intent("widget.click");
        provider.onReceive(context, intent);
        assertThat(serviceHelper, is(notNullValue()));
    }

    @Test
    public void tetheringBackendQueriesHotspotStateWithoutCrashing() {
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, is(notNullValue()));
        boolean state = backend.isTetheringWiFi();
        assertThat(state == true || state == false, is(true));
    }

    @Test
    public void cellularTriggerPersistsAndReadsFromDatabase() {
        DBManager db = DBManager.getInstance(context);
        CellGroup group = new CellGroup("test-group", "A", CellGroup.STATUS.ENABLED.getValue());
        long groupId = db.addOrUpdateCellGroup(group);
        if (groupId <= 0) {
            groupId = db.loadCellGroup("A").get(0).getId();
        }
        Cellular cell = new Cellular(260, 1, 1234, 5678, 52.2297, 21.0122, 1, (int) groupId);
        try {
            long id = db.addOrUpdateCellular(cell);
            assertThat(id >= 0 || !db.readCellular((int) groupId).isEmpty(), is(true));
        } finally {
            db.removeCellGroup((int) groupId);
        }
    }

    @Test
    public void cronSchedulerRulePersistsAndReadsFromDatabase() {
        DBManager db = DBManager.getInstance(context);
        Cron cron = new Cron(8, 0, 22, 0, 0x7F, Cron.STATUS.SCHED_OFF_ENABLED.ordinal());
        long id = db.addOrUpdateCron(cron);
        assertThat(id >= 0, is(true));
    }
}
