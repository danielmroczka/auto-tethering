package com.labs.dm.auto_tethering;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.db.SimCard;
import com.labs.dm.auto_tethering.provider.GoogleGeoLocationProvider;
import com.labs.dm.auto_tethering.service.TetheringService;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackend;
import com.labs.dm.auto_tethering.service.tethering.TetheringBackendFactory;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.text.IsEmptyString.isEmptyOrNullString;

/**
 * Local instrumented integration tests verifying core application flows on a device or emulator.
 * Run with: ./gradlew connectedDebugAndroidTest --no-daemon
 */
@RunWith(AndroidJUnit4.class)
public class AppFlowsIntegrationTest {

    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void appContextUsesExpectedPackageName() {
        assertThat(context.getPackageName(), is("com.labs.dm.auto_tethering"));
    }

    @Test
    public void backendFactoryCreatesValidBackend() {
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, is(notNullValue()));
        assertThat(backend.getName(), is(not(isEmptyOrNullString())));
    }

    @Test
    public void immutablePendingIntentFlagsIncludeImmutableBit() {
        int flags = Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        assertThat((flags & PendingIntent.FLAG_IMMUTABLE) != 0, is(true));
        assertThat((flags & PendingIntent.FLAG_UPDATE_CURRENT) != 0, is(true));
    }

    @Test
    public void databaseSimCardPersistAndWhitelistCheckWorks() {
        DBManager db = DBManager.getInstance(context);
        String testSsn = "integration-test-ssn-001";
        SimCard card = new SimCard(testSsn, "000000000", 0);
        try {
            db.addSimCard(card);
            assertThat(db.isOnWhiteList(testSsn), is(true));
        } finally {
            db.removeSimCard(testSsn);
        }
    }

    @Test
    public void tetheringServiceStartsAndStopsCleanly() {
        Intent serviceIntent = new Intent(context, TetheringService.class);
        context.startService(serviceIntent);
        context.stopService(serviceIntent);
    }

    @Test
    public void openCellIdProviderHandlesNullItemSafely() {
        GoogleGeoLocationProvider provider = new GoogleGeoLocationProvider();
        provider.loadLocationFromService(null);
    }

    @Test
    public void showToastDoesNotCrashOnAndroid11Plus() {
        Utils.showToast(context, "Integration test toast");
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
}
