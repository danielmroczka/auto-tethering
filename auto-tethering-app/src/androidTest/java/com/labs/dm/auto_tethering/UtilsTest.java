package com.labs.dm.auto_tethering;

import android.location.Location;
import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.labs.dm.auto_tethering.db.Cellular;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class UtilsTest {

    @Test
    public void connectedClients() {
        assertEquals(0, Utils.connectedClients());
    }

    @Test
    public void getBestLocation() {
        Location location = Utils.getBestLocation(InstrumentationRegistry.getTargetContext());
        assertNotNull(location);
    }

    @Test
    public void getCellInfo() {
        Cellular cellular = Utils.getCellInfo(InstrumentationRegistry.getTargetContext());
        assertTrue(cellular.isValid());
    }

}