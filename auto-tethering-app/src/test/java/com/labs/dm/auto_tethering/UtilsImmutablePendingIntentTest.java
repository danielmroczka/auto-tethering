package com.labs.dm.auto_tethering;

import android.app.PendingIntent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

@RunWith(RobolectricTestRunner.class)
public class UtilsImmutablePendingIntentTest {

    @Test
    @Config(sdk = 26)
    public void addsImmutableFlagOnApi26() {
        int result = Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        assertThat(result, is(PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    @Test
    @Config(sdk = 33)
    public void addsImmutableFlagOnApi33() {
        int result = Utils.immutablePendingIntentFlags(0);
        assertThat(result, is(PendingIntent.FLAG_IMMUTABLE));
    }
}
