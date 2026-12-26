package com.labs.dm.auto_tethering.service.tethering;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 26)
public class LegacyTetheringBackendTest {

    private LegacyTetheringBackend backend;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        backend = new LegacyTetheringBackend(context);
    }

    @Test
    public void returnsExpectedName() {
        assertThat(backend.getName(), is("Legacy"));
    }

    @Test
    public void mobileDataReturnsFalseOnApi26Plus() {
        assertThat(backend.setMobileDataEnabled(true), is(false));
    }
}
