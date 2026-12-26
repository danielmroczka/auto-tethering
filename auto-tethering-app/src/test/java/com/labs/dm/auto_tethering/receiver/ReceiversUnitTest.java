package com.labs.dm.auto_tethering.receiver;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.preference.PreferenceManager;

import com.labs.dm.auto_tethering.TetherIntents;
import com.labs.dm.auto_tethering.ui.BluetoothLock;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplication;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies broadcast receiver translation logic and null safety on Android 7-10.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class ReceiversUnitTest {

    private Context context;
    private ShadowApplication shadowApp;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        shadowApp = Shadows.shadowOf(RuntimeEnvironment.getApplication());
        BluetoothLock.fromTask = false;
        BluetoothLock.connectedFromReceiver = false;
    }

    @Test
    public void networkReceiverTranslatesWifiApStates() {
        NetworkConnectionReceiver receiver = new NetworkConnectionReceiver();

        Intent enabled = new Intent(NetworkConnectionReceiver.WIFI_AP_STATE_CHANGED_ACTION);
        enabled.putExtra(WifiManager.EXTRA_WIFI_STATE, 13); // WIFI_AP_STATE_ENABLED
        receiver.onReceive(context, enabled);

        Intent disabled = new Intent(NetworkConnectionReceiver.WIFI_AP_STATE_CHANGED_ACTION);
        disabled.putExtra(WifiManager.EXTRA_WIFI_STATE, 11); // WIFI_AP_STATE_DISABLED
        receiver.onReceive(context, disabled);

        Intent failed = new Intent(NetworkConnectionReceiver.WIFI_AP_STATE_CHANGED_ACTION);
        failed.putExtra(WifiManager.EXTRA_WIFI_STATE, NetworkConnectionReceiver.WIFI_AP_STATE_FAILED);
        receiver.onReceive(context, failed);

        List<Intent> broadcasts = shadowApp.getBroadcastIntents();
        assertEquals(3, broadcasts.size());
        assertEquals(TetherIntents.EVENT_TETHER_ON, broadcasts.get(0).getAction());
        assertEquals(TetherIntents.EVENT_TETHER_OFF, broadcasts.get(1).getAction());
        assertEquals(TetherIntents.EVENT_TETHER_FAILED, broadcasts.get(2).getAction());
    }

    @Test
    public void networkReceiverHandlesNullIntentSafely() {
        NetworkConnectionReceiver receiver = new NetworkConnectionReceiver();
        receiver.onReceive(context, null);
        receiver.onReceive(context, new Intent());
        assertTrue(shadowApp.getBroadcastIntents().isEmpty());
    }

    @Test
    public void chargeReceiverHandlesNullIntentSafely() {
        ChargeBroadcastReceiver receiver = new ChargeBroadcastReceiver();
        receiver.onReceive(context, null);
        receiver.onReceive(context, new Intent());
    }

    @Test
    public void bluetoothReceiverSkipsWhenLockedAndHandlesNullDevice() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().putBoolean("bt.incoming.listen", true).commit();

        BluetoothBroadcastReceiver receiver = new BluetoothBroadcastReceiver();
        BluetoothLock.fromTask = true;
        receiver.onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_CONNECTED));
        assertFalse("BluetoothLock.fromTask must be reset", BluetoothLock.fromTask);

        // Should not throw when EXTRA_DEVICE is absent
        receiver.onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_CONNECTED));
        receiver.onReceive(context, new Intent(BluetoothDevice.ACTION_ACL_DISCONNECTED));
        receiver.onReceive(context, null);
    }
}
