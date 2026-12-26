package com.labs.dm.auto_tethering;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;

import com.labs.dm.auto_tethering.activity.AboutActivity;
import com.labs.dm.auto_tethering.activity.MainActivity;
import com.labs.dm.auto_tethering.activity.ScheduleActivity;
import com.labs.dm.auto_tethering.activity.SimCardListActivity;
import com.labs.dm.auto_tethering.db.DBManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.CoreMatchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Local Espresso UI and navigation flow tests across all main screens of the app.
 *
 * Run locally:
 * ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.labs.dm.auto_tethering.UiFlowsEspressoTest --no-daemon
 */
@RunWith(AndroidJUnit4.class)
public class UiFlowsEspressoTest {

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
    public void mainActivityNavigatesThroughSourceOfActivationScreens() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Service activation")).check(matches(isDisplayed()));
            onView(withText("Source of activation")).check(matches(isDisplayed())).perform(click());

            // Verify all core Source of Activation entries are visible
            onView(withText("Time Scheduler")).check(matches(isDisplayed()));
            onView(withText("USB/AC activation")).check(matches(isDisplayed()));
            onView(withText("Cellular Network")).check(matches(isDisplayed()));
            onView(withText("Bluetooth activation")).check(matches(isDisplayed()));

            // Open USB/AC activation and verify the fixed English copy + persistence
            onView(withText("USB/AC activation")).perform(click());
            onView(withText("Activate tethering on power connection")).check(matches(isDisplayed())).perform(click());
            assertTrue("Clicking USB activation checkbox should persist preference",
                    prefs.getBoolean("usb.activate.on.connect", false));
        }
    }

    @Test
    public void aboutActivityDisplaysVersionAndBuildTime() {
        try (ActivityScenario<AboutActivity> scenario = ActivityScenario.launch(AboutActivity.class)) {
            onView(withId(R.id.versionTextView))
                    .check(matches(isDisplayed()))
                    .check(matches(withText(containsString("version:"))))
                    .check(matches(withText(containsString("build:"))));
        }
    }

    @Test
    public void scheduleActivityCreatesAndPersistsCronRule() {
        try (ActivityScenario<ScheduleActivity> scenario = ActivityScenario.launch(ScheduleActivity.class)) {
            onView(withId(R.id.btnMonday)).perform(click());
            onView(withId(R.id.btnOk)).perform(click());
            assertEquals("Saving a schedule with Monday selected should persist 1 cron rule",
                    1, db.getCrons().size());
        }
    }

    @Test
    public void simCardListAndLogActivitiesLaunchCleanly() {
        try (ActivityScenario<SimCardListActivity> scenario = ActivityScenario.launch(SimCardListActivity.class)) {
            scenario.onActivity(activity -> assertTrue(!activity.isFinishing()));
        }
        try (ActivityScenario<LogActivity> scenario = ActivityScenario.launch(LogActivity.class)) {
            scenario.onActivity(activity -> assertTrue(!activity.isFinishing()));
        }
    }
}
