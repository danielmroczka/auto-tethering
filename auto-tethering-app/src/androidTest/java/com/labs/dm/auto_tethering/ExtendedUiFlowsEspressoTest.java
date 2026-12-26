package com.labs.dm.auto_tethering;

import android.Manifest;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;

import com.labs.dm.auto_tethering.activity.ConfigurationActivity;
import com.labs.dm.auto_tethering.activity.MainActivity;
import com.labs.dm.auto_tethering.activity.ScheduleActivity;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.DBManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.CoreMatchers.anything;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Extended Espresso UI and validation tests covering sub-screens, schedule validation,
 * widget configuration, and configuration changes on an emulator or device.
 */
@RunWith(AndroidJUnit4.class)
public class ExtendedUiFlowsEspressoTest {

    @Rule
    public GrantPermissionRule permissionRule = GrantPermissionRule.grant(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
    );

    private Context context;
    private SharedPreferences prefs;
    private DBManager db;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        db = DBManager.getInstance(context);
        prefs.edit().clear()
                .putString(AppProperties.LATEST_VERSION, String.valueOf(BuildConfig.VERSION_CODE))
                .commit();
        db.removeAllData();
    }

    @After
    public void tearDown() {
        db.removeAllData();
        prefs.edit().clear().commit();
    }

    @Test
    public void bluetoothAndSimSubScreensToggleAndPersistPreferences() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Source of activation")).perform(click());

            // Bluetooth activation sub-screen
            onView(withText("Bluetooth activation")).perform(click());
            onView(withText("Listen for BT connection")).check(matches(isDisplayed())).perform(click());
            assertTrue("bt.incoming.listen should persist as true",
                    prefs.getBoolean("bt.incoming.listen", false));
            Espresso.pressBack();

            // SIM Card settings sub-screen
            onView(withText("SIM Card settings")).perform(click());
            onView(withText("SIM card whitelist activation")).check(matches(isDisplayed())).perform(click());
            assertTrue("activate.simcard should persist as true",
                    prefs.getBoolean(AppProperties.ACTIVATE_ON_SIMCARD, false));
        }
    }

    @Test
    public void scheduleActivityRejectsEmptyDaysAndDuplicateRules() {
        // Attempt saving with no days selected (all 7 days default to checked in layout)
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(ScheduleActivity.class)) {
            int[] dayButtons = {
                    R.id.btnMonday, R.id.btnTuesday, R.id.btnWednesday,
                    R.id.btnThursday, R.id.btnFriday, R.id.btnSaturday, R.id.btnSunday
            };
            for (int dayId : dayButtons) {
                onView(withId(dayId)).perform(click());
            }
            onView(withId(R.id.btnOk)).perform(click());
            assertEquals("Schedule with no day selected must not be saved", 0, db.getCrons().size());
        }

        // Insert a rule directly, then attempt duplicate via UI with same Monday toggle
        Cron existing = new Cron(8, 0, 18, 0, 1, Cron.STATUS.SCHED_OFF_ENABLED.getValue());
        long id = db.addOrUpdateCron(existing);
        assertTrue(id > 0);
        assertEquals(1, db.getCrons().size());

        // Edit existing rule and try saving without changing anything -> updates existing row (still 1)
        Intent editIntent = new Intent(context, ScheduleActivity.class);
        editIntent.putExtra("cronId", (int) id);
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(editIntent)) {
            onView(withId(R.id.btnMonday)).check(matches(isChecked()));
            onView(withId(R.id.btnOk)).perform(click());
            assertEquals("Updating existing cron rule must not duplicate rows", 1, db.getCrons().size());
        }
    }

    @Test
    public void scheduleActivityKeepsAtLeastOneTimeCheckboxChecked() {
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(ScheduleActivity.class)) {
            onView(withId(R.id.chkScheduleOff)).check(matches(isChecked()));
            onView(withId(R.id.chkScheduleOn)).check(matches(isChecked()));

            // Uncheck OFF -> allowed because ON is still checked
            onView(withId(R.id.chkScheduleOff)).perform(click());
            // Try unchecking ON as well -> app must keep ON checked
            onView(withId(R.id.chkScheduleOn)).perform(click());
            onView(withId(R.id.chkScheduleOn)).check(matches(isChecked()));
        }
    }

    @Test
    public void scheduleActivityEditsExistingRuleDayMask() {
        Cron cron = new Cron(23, 0, 7, 0, 1, Cron.STATUS.SCHED_OFF_ENABLED.getValue()); // Monday
        long id = db.addOrUpdateCron(cron);
        assertTrue(id > 0);

        Intent editIntent = new Intent(context, ScheduleActivity.class);
        editIntent.putExtra("cronId", (int) id);
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(editIntent)) {
            onView(withId(R.id.btnMonday)).check(matches(isChecked()));
            onView(withId(R.id.btnTuesday)).perform(click());
            onView(withId(R.id.btnOk)).perform(click());
        }

        Cron updated = db.getCron((int) id);
        assertEquals("Expected Monday (1) + Tuesday (2) = mask 3", 3, updated.getMask());
    }

    @Test
    public void mainActivitySurvivesRecreateConfigurationChange() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Service activation")).check(matches(isDisplayed()));
            scenario.recreate();
            onView(withText("Service activation")).check(matches(isDisplayed()));
        }
    }

    @Test
    public void scheduleActivitySurvivesRecreateConfigurationChange() {
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(ScheduleActivity.class)) {
            onView(withId(R.id.btnMonday)).perform(click());
            scenario.recreate();
            onView(withId(R.id.btnMonday)).check(matches(isDisplayed()));
            onView(withId(R.id.btnOk)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void configurationActivityLaunchesWithWidgetId() {
        Intent intent = new Intent(context, ConfigurationActivity.class);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42);
        try (ActivityScenario<ConfigurationActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> assertTrue(!activity.isFinishing()));
        }
    }
}
