package com.labs.dm.auto_tethering.service.tethering;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.MatcherAssert.assertThat;

@RunWith(RobolectricTestRunner.class)
public class TetheringBackendFactoryTest {

    @Test
    @Config(sdk = 27)
    public void createsLegacyBackendOnAndroid81() {
        Context context = RuntimeEnvironment.getApplication();
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, instanceOf(LegacyTetheringBackend.class));
    }

    @Test
    @Config(sdk = 33)
    public void createsFallbackBackendOnAndroid13WithoutShizuku() {
        Context context = RuntimeEnvironment.getApplication();
        TetheringBackend backend = TetheringBackendFactory.create(context);
        assertThat(backend, instanceOf(FallbackTetheringBackend.class));
    }
}
