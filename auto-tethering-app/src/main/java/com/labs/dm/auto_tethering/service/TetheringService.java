package com.labs.dm.auto_tethering.service;

import android.Manifest;
import android.app.IntentService;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.preference.PreferenceManager;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyManager;

import com.labs.dm.auto_tethering.AppProperties;
import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.R;
import com.labs.dm.auto_tethering.TetherIntents;
import com.labs.dm.auto_tethering.Utils;
import com.labs.dm.auto_tethering.activity.MainActivity;
import com.labs.dm.auto_tethering.db.Cellular;
import com.labs.dm.auto_tethering.db.Cron;
import com.labs.dm.auto_tethering.db.Cron.STATUS;
import com.labs.dm.auto_tethering.db.DBManager;
import com.labs.dm.auto_tethering.receiver.ChargeBroadcastReceiver;
import com.labs.dm.auto_tethering.receiver.NetworkConnectionReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringStateReceiver;
import com.labs.dm.auto_tethering.receiver.TetheringWidgetProvider;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;

import static android.content.Intent.ACTION_BATTERY_CHANGED;
import static android.content.Intent.ACTION_POWER_CONNECTED;
import static android.content.Intent.ACTION_POWER_DISCONNECTED;
import static android.telephony.PhoneStateListener.LISTEN_NONE;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_3G;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_KEEP_SERVICE;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_ON_ROAMING;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_ON_ROAMING_HC;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_ON_SIMCARD;
import static com.labs.dm.auto_tethering.AppProperties.ACTIVATE_TETHERING;
import static com.labs.dm.auto_tethering.AppProperties.BT_TIMER_INTERVAL;
import static com.labs.dm.auto_tethering.AppProperties.BT_TIMER_START_DELAY;
import static com.labs.dm.auto_tethering.AppProperties.CHANNEL_ID;
import static com.labs.dm.auto_tethering.AppProperties.DATAUSAGE_TIMER_INTERVAL;
import static com.labs.dm.auto_tethering.AppProperties.DATAUSAGE_TIMER_START_DELAY;
import static com.labs.dm.auto_tethering.AppProperties.DEFAULT_IDLE_TETHERING_OFF_TIME;
import static com.labs.dm.auto_tethering.AppProperties.IDLE_3G_OFF;
import static com.labs.dm.auto_tethering.AppProperties.IDLE_3G_OFF_TIME;
import static com.labs.dm.auto_tethering.AppProperties.IDLE_TETHERING_OFF;
import static com.labs.dm.auto_tethering.AppProperties.IDLE_TETHERING_OFF_TIME;
import static com.labs.dm.auto_tethering.AppProperties.RETURN_TO_PREV_STATE;
import static com.labs.dm.auto_tethering.AppProperties.SILENT_CHANNEL_ID;
import static com.labs.dm.auto_tethering.TetherIntents.BT_CONNECTED;
import static com.labs.dm.auto_tethering.TetherIntents.BT_DISCONNECTED;
import static com.labs.dm.auto_tethering.TetherIntents.BT_START_SEARCH;
import static com.labs.dm.auto_tethering.TetherIntents.BT_START_TASKSEARCH;
import static com.labs.dm.auto_tethering.TetherIntents.BT_STOP;
import static com.labs.dm.auto_tethering.TetherIntents.CHANGE_CELL;
import static com.labs.dm.auto_tethering.TetherIntents.CHANGE_NETWORK_STATE;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_MOBILE_OFF;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_MOBILE_ON;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_TETHER_FAILED;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_TETHER_OFF;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_TETHER_ON;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_WIFI_OFF;
import static com.labs.dm.auto_tethering.TetherIntents.EVENT_WIFI_ON;
import static com.labs.dm.auto_tethering.TetherIntents.EXIT;
import static com.labs.dm.auto_tethering.TetherIntents.RESUME;
import static com.labs.dm.auto_tethering.TetherIntents.SERVICE_ON;
import static com.labs.dm.auto_tethering.TetherIntents.TEMPERATURE_ABOVE_LIMIT;
import static com.labs.dm.auto_tethering.TetherIntents.TEMPERATURE_BELOW_LIMIT;
import static com.labs.dm.auto_tethering.TetherIntents.TETHERING;
import static com.labs.dm.auto_tethering.TetherIntents.USB_OFF;
import static com.labs.dm.auto_tethering.TetherIntents.USB_ON;
import static com.labs.dm.auto_tethering.TetherIntents.WIDGET;
import static com.labs.dm.auto_tethering.Utils.adapterDayOfWeek;
import static com.labs.dm.auto_tethering.Utils.getDefaultWifiConfiguration;
import static com.labs.dm.auto_tethering.service.ServiceAction.BLUETOOTH_INTERNET_TETHER_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.BLUETOOTH_INTERNET_TETHER_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.CELL_INTERNET_TETHER_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.CELL_INTERNET_TETHER_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.DATA_USAGE_EXCEED_LIMIT;
import static com.labs.dm.auto_tethering.service.ServiceAction.INTERNET_IDLE_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.INTERNET_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.INTERNET_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.SCHEDULED_INTERNET_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.SCHEDULED_INTERNET_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.SCHEDULED_TETHER_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.SCHEDULED_TETHER_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.TEMP_TETHER_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.TEMP_TETHER_ON;
import static com.labs.dm.auto_tethering.service.ServiceAction.TETHER_IDLE_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.TETHER_OFF;
import static com.labs.dm.auto_tethering.service.ServiceAction.TETHER_ON;

/**
 * Created by Daniel Mroczka
 */
public class TetheringService extends IntentService {

    private static final String TAG = "TetheringService";
    private static final int CHECK_DELAY = 5;
    private static final int NOTIFICATION_ID = 1234;
    private static final int MINUTE_IN_MS = 60000;
    private static final long TETHERING_TIMEOUT_MS = 15000L;

    private boolean forceOff = false, forceOn = false;
    private boolean changeMobileState;
    private boolean initial3GStatus, initialTetheredStatus, initialBluetoothStatus, initialWifiStatus, wifiWasEnabled;
    private boolean tetheringProcessing;
    private long tetheringProcessingSince;
    private boolean blockForceInternet;
    private boolean runFromActivity;
    private boolean flag = true;
    private boolean internetOn;
    private long lastAccess = getTime().getTimeInMillis();
    private BroadcastReceiver receiver;
    private final List<BroadcastReceiver> dynamicReceivers = new ArrayList<>();
    private String lastNotificationTickerText;
    private String connectedDeviceName;
    private List<Cron> crons;
    private SharedPreferences prefs;
    private ServiceHelper serviceHelper;
    private Notification notification;
    private Timer bluetoothTimer, dataUsageTimer;
    private TimerTask dataUsageTask, bluetoothTask;
    private MyPhoneStateListener myPhoneStateListener;

    enum ScheduleResult {
        ON, OFF, NONE
    }

    private enum Status {
        DEFAULT,
        DEACTIVATED_ON_IDLE,
        ACTIVATED_ON_SCHEDULE,
        DEACTIVATED_ON_SCHEDULE,
        USB_ON,
        DATA_USAGE_LIMIT_EXCEED,
        ACTIVATED_ON_CELL, DEACTIVATED_ON_CELL,
        TEMPERATURE_OFF,
        BT
    }

    private Status previousStatus, status = Status.DEFAULT;

    private static final String[] EVENTS = {TETHERING, WIDGET, RESUME, EXIT, USB_ON, USB_OFF,
            BT_STOP, BT_CONNECTED, BT_DISCONNECTED, BT_START_SEARCH, BT_START_TASKSEARCH, TEMPERATURE_ABOVE_LIMIT, TEMPERATURE_BELOW_LIMIT, CHANGE_NETWORK_STATE, TetherIntents.TETHER_ON, TetherIntents.TETHER_OFF, TetherIntents.INTERNET_ON, TetherIntents.INTERNET_OFF,
            EVENT_TETHER_OFF, EVENT_TETHER_ON, EVENT_TETHER_FAILED, EVENT_MOBILE_OFF, EVENT_MOBILE_ON, EVENT_WIFI_OFF, EVENT_WIFI_ON, SERVICE_ON, CHANGE_CELL, ACTION_BATTERY_CHANGED
    };

    public TetheringService() {
        super(TAG);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        serviceHelper = new ServiceHelper(getApplicationContext());
        onChangeProperties();
        init();
        registerReceivers();
        registerTimeTask();
        createNotificationChannels();
    }

    private void registerTimeTask() {
        dataUsageTask = new DataUsageTimerTask(getApplicationContext());
        bluetoothTask = new BluetoothTimerTask(getApplicationContext());
        bluetoothTimer = new Timer();
        dataUsageTimer = new Timer();
        dataUsageTimer.schedule(dataUsageTask, DATAUSAGE_TIMER_START_DELAY, DATAUSAGE_TIMER_INTERVAL);
        if (prefs.getBoolean("bt.incoming.listen", false)) {
            bluetoothTimer.schedule(bluetoothTask, BT_TIMER_START_DELAY, BT_TIMER_INTERVAL);
        }
    }

    /**
     * Since Android 26 (Oreo) some broadcasts can no longer register broadcast receivers for implicit broadcasts in their manifest.
     *
     * @see <a href="https://developer.android.com/guide/components/broadcast-exceptions">Implicit Broadcast Exceptions</a>
     */
    private void registerReceivers() {
        // Own receivers
        receiver = new TetheringServiceReceiver();
        registerDynamicReceiver(receiver, EVENTS);

        // Register receivers declared in Manifest (required dynamically on Android 8.0+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            registerDynamicReceiver(new ChargeBroadcastReceiver(), ACTION_POWER_CONNECTED, ACTION_POWER_DISCONNECTED);
            registerDynamicReceiver(new TetheringWidgetProvider(), "android.appwidget.action.APPWIDGET_UPDATE");
            registerDynamicReceiver(new NetworkConnectionReceiver(), "android.net.conn.CONNECTIVITY_CHANGE", "android.net.wifi.WIFI_AP_STATE_CHANGED");
            registerDynamicReceiver(new TetheringStateReceiver(), "android.net.wifi.WIFI_AP_STATE_CHANGED");
        }
    }

    private void registerDynamicReceiver(BroadcastReceiver broadcastReceiver, String... actions) {
        serviceHelper.registerReceiver(broadcastReceiver, actions);
        dynamicReceivers.add(broadcastReceiver);
    }

    @Override
    public void onStart(Intent intent, int startId) {
        super.onStart(intent, startId);
        MyLog.clean();
        runAsForeground();
        if (prefs.getBoolean("data.limit.startup.reset", false)) {
            MyLog.i("Datausage", "Reset data usage at startup");
            Utils.resetDataUsageStat(prefs, -ServiceHelper.getDataUsage(), 0);
            Intent onIntent = new Intent(TetherIntents.DATA_USAGE);
            onIntent.putExtra("value", 0);
        }

        myPhoneStateListener = new MyPhoneStateListener(getApplicationContext());
        final TelephonyManager telManager = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
        int events = PhoneStateListener.LISTEN_CELL_LOCATION;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            telManager.listen(myPhoneStateListener, events);
        }
    }

    private void init() {
        initial3GStatus = serviceHelper.isConnectedToInternetThroughMobile();
        initialTetheredStatus = serviceHelper.isTetheringWiFi();
        initialBluetoothStatus = serviceHelper.isBluetoothActive();
        initialWifiStatus = serviceHelper.isConnectedToInternetThroughWiFi();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        MyLog.i(TAG, "onStartCommand");
        runAsForeground();
        if (intent != null) {
            runFromActivity = intent.getBooleanExtra("runFromActivity", false);
            int state = intent.getIntExtra("state", -1);
            if (state == 1) {
                execute(TETHER_OFF);
            } else if (state == 0) {
                execute(TETHER_ON);
            }
            if (intent.getBooleanExtra("usb.on", false)) {
                sendBroadcast(new Intent(USB_ON));
            }
        }

        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    protected void onHandleIntent(Intent intent) {
        if (isServiceActivated()) {
            showNotification(getString(R.string.service_started), getNotificationIcon());
            if (checkState(true)) {
                onService();
            }
        }

        while (flag) {
            try {
                if (!(forceOff || forceOn) && (isServiceActivated() || keepService())) {
                    if (checkState(true)) {
                        boolean idle = checkIdle();
                        ScheduleResult res = scheduler();
                        if (res == ScheduleResult.OFF) {
                            execute(SCHEDULED_INTERNET_OFF, SCHEDULED_TETHER_OFF);
                        } else if (res == ScheduleResult.ON) {
                            setStatus(Status.DEFAULT);
                            if (isActivated3G()) {
                                execute(SCHEDULED_INTERNET_ON);
                            }
                            execute(SCHEDULED_TETHER_ON);
                        } else if (idle && serviceHelper.isTetheringWiFi()) {
                            if (check3GIdle()) {
                                execute(INTERNET_IDLE_OFF);
                            }
                            if (checkWifiIdle()) {
                                execute(TETHER_IDLE_OFF);
                            }
                        } else if (status == Status.DEFAULT) {
                            onService();
                        }
                    }
                } else if (forceOn) {
                    if (!blockForceInternet && !serviceHelper.isConnectedToInternetThroughMobile()) {
                        execute(INTERNET_ON);
                    }
                    if (!serviceHelper.isTetheringWiFi()) {
                        execute(TETHER_ON);
                    }
                }
                if (!keepService()) {
                    flag = false;
                }

                long usage = ServiceHelper.getDataUsage() + prefs.getLong("data.usage.removeAllData.value", 0);
                String dataLimitValue = prefs.getString("data.limit.value", "0");
                int dataLimit = Utils.strToInt(dataLimitValue, 0);

                if (prefs.getBoolean("data.limit.on", false) && (usage / (1048576f) > dataLimit)) {
                    execute(DATA_USAGE_EXCEED_LIMIT);
                } else if (status == Status.DATA_USAGE_LIMIT_EXCEED) {
                    setStatus(Status.DEFAULT);
                }

                TimeUnit.SECONDS.sleep(CHECK_DELAY);
            } catch (InterruptedException e) {
                MyLog.e(TAG, e);
            }
        }
    }

    private boolean onActivationList(String type, Cellular current) {
        List<Cellular> actives = DBManager.getInstance(this).readCellular(type);
        return actives.indexOf(current) >= 0;
    }

    private void checkCellular() {
        Cellular current = Utils.getCellInfo(getApplicationContext());

        boolean isOnActivationList = onActivationList("A", current);
        boolean isOnDeactivationList = onActivationList("D", current);

        if (!serviceHelper.isTetheringWiFi() && isOnActivationList && usbConnection()) {
            execute(CELL_INTERNET_TETHER_ON);
        } else if (serviceHelper.isTetheringWiFi() && isOnDeactivationList) {
            execute(CELL_INTERNET_TETHER_OFF);
        } else if (serviceHelper.isTetheringWiFi() && !isOnActivationList
                && (status == Status.ACTIVATED_ON_CELL || status == Status.DEACTIVATED_ON_CELL)) {
            execute(CELL_INTERNET_TETHER_OFF);
        }
    }

    private boolean batteryAboveLimit() {
        boolean chkBatteryLvl = prefs.getBoolean("usb.off.battery.lvl", false);
        boolean isConnected = serviceHelper.isPluggedToPower();
        int lvlValue = Utils.strToInt(prefs.getString("usb.off.battery.lvl.value", "15"), 15);
        return isConnected || !chkBatteryLvl || 100f * serviceHelper.batteryLevel() >= lvlValue;
    }

    /**
     * Returns true if properties is set 'usbConnection.only.when.connected' and device is plugged
     * to usbConnection/AC charger or if current battery level is above on limit
     *
     * @return
     */
    private boolean usbConnection() {
        boolean flag = prefs.getBoolean("usb.only.when.connected", false);
        return (!flag || serviceHelper.isPluggedToPower()) && batteryAboveLimit();
    }

    private boolean keepService() {
        return prefs.getBoolean(ACTIVATE_KEEP_SERVICE, true);
    }

    /**
     * Turns tethering in separate thread.
     *
     * @param state
     * @return true if changed the state or false if not
     */
    private boolean tetheringAsyncTask(boolean state) {
        if (serviceHelper.isTetheringWiFi() == state) {
            return false;
        }

        if (state && !checkState(state)) {
            return false;
        }

        if (state && prefs.getBoolean("wifi.connected.block.tethering", false) && serviceHelper.isConnectedToInternetThroughWiFi()) {
            connectedDeviceName = null;
            showNotification("Tethering blocked due to active connection to WiFi Network", getNotificationIcon());
            return false;
        }

        if (tetheringProcessing) {
            if (System.currentTimeMillis() - tetheringProcessingSince < TETHERING_TIMEOUT_MS) {
                return false;
            }
            MyLog.w(TAG, "Resetting stale tetheringProcessing lock after timeout");
            tetheringProcessing = false;
        }

        tetheringProcessing = true;
        tetheringProcessingSince = System.currentTimeMillis();
        if (state && !serviceHelper.isTetheringWiFi()) {
            wifiWasEnabled = serviceHelper.isWifiEnabled();
        }

        updateLastAccess();
        boolean dispatched = serviceHelper.setWifiTethering(state, getDefaultWifiConfiguration(TetheringService.this, prefs));
        if (!dispatched) {
            tetheringProcessing = false;
            return false;
        }
        return true;
    }

    /**
     * Turns mobile data in separate thread.
     *
     * @param state
     * @return true if changed the state or false if not
     */
    private boolean internetAsyncTask(boolean state) {
        if (serviceHelper.isConnectedToInternetThroughMobile() == state) {
            return false;
        }
        if (state && !checkState(state)) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            MyLog.d(TAG, "Current Android OS doesn't support turn mobile data!");
            return false;
        }

        internetOn = state;
        serviceHelper.setMobileDataEnabled(state);
        return true;
    }

    private boolean checkState(boolean state) {
        boolean res = doCheckState(state);
        if (!res) {
            internetAsyncTask(false);
            tetheringAsyncTask(false);
        }
        return res;
    }

    private boolean doCheckState(boolean state) {
        if (!isCorrectSimCard()) {
            showNotification(getString(R.string.simcard_service_disabled), R.drawable.app_off);
            return false;
        }

        if (!allowRoaming()) {
            showNotification(getString(R.string.roaming_service_disabled), R.drawable.app_off);
            return false;
        }

        if (state && Utils.isAirplaneModeOn(getApplicationContext())) {
            showNotification("Tethering blocked due to activated Airplane Mode", getNotificationIcon());
            return false;
        }

        if (!usbConnection()) {
            showNotification("Tethering blocked due to USB disconnection or battery settings", getNotificationIcon());
            return false;
        }

        return true;
    }

    private boolean isServiceActivated() {
        return runFromActivity || prefs.getBoolean(AppProperties.ACTIVATE_ON_STARTUP, false);
    }

    /**
     * Iterates through all cron items.
     *
     * @return ScheduleResult
     */
    private ScheduleResult scheduler() {
        onChangeProperties();
        return evaluateSchedule(crons, getTime(), CHECK_DELAY);
    }

    static ScheduleResult evaluateSchedule(List<Cron> crons, Calendar now, int checkDelaySeconds) {
        if (crons == null || crons.isEmpty()) {
            return ScheduleResult.NONE;
        }
        boolean state = false;
        boolean changed = false;
        long nowMs = now.getTimeInMillis();
        int dayBit = (int) Math.pow(2, adapterDayOfWeek(now.get(Calendar.DAY_OF_WEEK)));

        for (Cron cron : crons) {
            boolean matchedMask = (cron.getMask() & dayBit) > 0;
            boolean active = cron.getStatus() == STATUS.SCHED_OFF_ENABLED.getValue();
            if (!active || !matchedMask) {
                continue;
            }

            Calendar timeOff = (Calendar) now.clone();
            adjustCalendar(timeOff, cron.getHourOff(), cron.getMinOff());
            Calendar timeOn = (Calendar) now.clone();
            adjustCalendar(timeOn, cron.getHourOn(), cron.getMinOn());

            if (cron.getHourOff() == -1) {
                long diff = nowMs - timeOn.getTimeInMillis();
                if (diff >= 0 && checkDelaySeconds * 1000L >= diff) {
                    return ScheduleResult.ON;
                }
            } else if (cron.getHourOn() == -1) {
                long diff = nowMs - timeOff.getTimeInMillis();
                if (diff >= 0 && checkDelaySeconds * 1000L >= diff) {
                    return ScheduleResult.OFF;
                }
            } else {
                long diff = nowMs - timeOn.getTimeInMillis();
                if (diff >= 0 && checkDelaySeconds * 1000L >= diff) {
                    changed = true;
                }
                long offMs = timeOff.getTimeInMillis();
                long onMs = timeOn.getTimeInMillis();
                boolean scheduled;
                if (offMs < onMs) {
                    // Same-day window (e.g. 08:00 off -> 18:00 on)
                    scheduled = offMs <= nowMs && nowMs < onMs;
                } else {
                    // Overnight window (e.g. 23:00 off -> 07:00 on)
                    scheduled = nowMs >= offMs || nowMs < onMs;
                }
                state |= scheduled;
            }
        }

        return state ? ScheduleResult.OFF : changed ? ScheduleResult.ON : ScheduleResult.NONE;
    }

    private static void adjustCalendar(Calendar calendar, int hour, int minute) {
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    private Calendar getTime() {
        return Calendar.getInstance();
    }

    /**
     * Returns true when idle settings are switched on and no client is connected
     *
     * @return
     */
    private boolean checkIdle() {
        Intent onIntent = new Intent(TetherIntents.CLIENTS);
        onIntent.putExtra("value", Utils.connectedClients());
        sendBroadcast(onIntent);
        if (prefs.getBoolean(IDLE_3G_OFF, false) || prefs.getBoolean(IDLE_TETHERING_OFF, false)) {
            if (Utils.connectedClients() > 0) {
                updateLastAccess();
                return false;
            }

            return true;
        } else {
            updateLastAccess();
            if (status == Status.DEACTIVATED_ON_IDLE) {
                setStatus(Status.DEFAULT);
            }
        }
        return false;
    }

    private void updateLastAccess() {
        lastAccess = getTime().getTimeInMillis();
    }

    private boolean check3GIdle() {
        if (prefs.getBoolean(IDLE_3G_OFF, false)) {
            int idle3gOffTime = Utils.strToInt(prefs.getString(IDLE_3G_OFF_TIME, "60"), 60);
            return getTime().getTimeInMillis() - lastAccess > idle3gOffTime * MINUTE_IN_MS;
        }

        return false;
    }

    private boolean checkWifiIdle() {
        if (prefs.getBoolean(IDLE_TETHERING_OFF, false)) {
            int idleTetheringOffTime = Utils.strToInt(prefs.getString(IDLE_TETHERING_OFF_TIME, DEFAULT_IDLE_TETHERING_OFF_TIME));
            return getTime().getTimeInMillis() - lastAccess > idleTetheringOffTime * MINUTE_IN_MS;
        }
        return false;
    }

    private void onChangeProperties() {
        crons = DBManager.getInstance(getApplicationContext()).getCrons();
    }

    private boolean isActivatedTethering() {
        return prefs.getBoolean(ACTIVATE_TETHERING, false) && usbConnection();
    }

    private boolean isActivated3G() {
        return prefs.getBoolean(ACTIVATE_3G, false) && usbConnection();
    }

    private boolean allowRoaming() {
        TelephonyManager manager = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
        boolean isRoaming = manager.isNetworkRoaming();
        boolean withinHomeCountry = manager.getNetworkCountryIso() != null && manager.getNetworkCountryIso().equals(manager.getSimCountryIso());
        boolean allowRoaming = prefs.getBoolean(ACTIVATE_ON_ROAMING, false);
        boolean allowRoamingHomeCountry = prefs.getBoolean(ACTIVATE_ON_ROAMING_HC, false);
        return (!isRoaming || (withinHomeCountry && allowRoamingHomeCountry) || allowRoaming);
    }

    private boolean isCorrectSimCard() {
        if (prefs.getBoolean(ACTIVATE_ON_SIMCARD, false)) {
            TelephonyManager tMgr = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            String simSerialNumber;
            try {
                simSerialNumber = tMgr.getSimSerialNumber();
            } catch (SecurityException ex) {
                MyLog.w(TAG, "Cannot read SIM serial number on this Android version: " + ex.getMessage());
                return false;
            }
            return simSerialNumber != null && DBManager.getInstance(getApplicationContext()).isOnWhiteList(simSerialNumber);
        } else {
            return true;
        }
    }

    private void runAsForeground() {
        if (notification == null) {
            this.notification = buildNotification(getString(R.string.service_started));
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification(String caption) {
        return buildNotification(caption, getNotificationIcon());
    }

    private int getNotificationIcon() {
        boolean tethering = serviceHelper.isTetheringWiFi();
        boolean internet = serviceHelper.isConnectedToInternetThroughMobile();

        if (tethering && internet) {
            return Color.GREEN;
        } else if (tethering || internet) {
            return Color.YELLOW;
        } else {
            return Color.RED;
        }
    }

    private Notification buildNotification(String caption, int color) {
        lastNotificationTickerText = caption;
        Notification notify;
        int piFlags = Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        Intent intent = new Intent(getApplicationContext(), MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(getApplicationContext(), 0, intent, piFlags);
        Intent exitIntent = new Intent(EXIT);
        PendingIntent exitPendingIntent = PendingIntent.getBroadcast(this, 0, exitIntent, piFlags);

        boolean showNotification = prefs.getBoolean("show.notification", true);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(getApplicationContext())
                .setTicker(caption)
                .setContentText(caption)
                .setContentTitle(getText(R.string.app_name))
                .setOngoing(true)
                .setColor(Color.DKGRAY)
                .setSmallIcon(R.drawable.app_white)
                .setContentIntent(pendingIntent)
                .setPriority(Notification.PRIORITY_HIGH)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(caption).setBigContentTitle(getText(R.string.app_name)));

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            builder.setChannelId(showNotification ? CHANNEL_ID : SILENT_CHANNEL_ID);
        }

        builder.addAction(buildAction());
        buildAdditionalAction(exitPendingIntent, builder);

        notify = builder.build();

        return notify;
    }

    private void buildAdditionalAction(PendingIntent exitPendingIntent, NotificationCompat.Builder builder) {
        int piFlags = Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        if (status == Status.DEACTIVATED_ON_IDLE) {
            Intent onResumeIntent = new Intent(RESUME);
            PendingIntent onResumePendingIntent = PendingIntent.getBroadcast(this, 0, onResumeIntent, piFlags);
            builder.addAction(R.drawable.ic_resume24, "Resume", onResumePendingIntent);
        } else if (status == Status.DATA_USAGE_LIMIT_EXCEED) {
            Intent onLimitIntent = new Intent(TetherIntents.UNLOCK);
            PendingIntent onLimitPendingIntent = PendingIntent.getBroadcast(this, 0, onLimitIntent, piFlags);
            builder.addAction(R.drawable.ic_unlocked, "Unlock", onLimitPendingIntent);
        }

        builder.addAction(R.drawable.ic_exit24, "Exit", exitPendingIntent);
    }

    @NonNull
    private NotificationCompat.Action buildAction() {
        Intent onIntent = new Intent(TETHERING);
        PendingIntent onPendingIntent = PendingIntent.getBroadcast(
                this, 0, onIntent, Utils.immutablePendingIntentFlags(PendingIntent.FLAG_UPDATE_CURRENT));

        int drawable = R.drawable.ic_wifi_on;
        String ticker = "Turn ON";

        if (forceOff && !forceOn) {
            drawable = R.drawable.ic_service24;
            ticker = "Service ON";
        } else if (forceOn && !forceOff) {
            drawable = R.drawable.ic_wifi_off;
            ticker = "Turn OFF";
        }

        return new NotificationCompat.Action.Builder(drawable, ticker, onPendingIntent).build();
    }

    private void updateNotification() {
        showNotification(lastNotificationTickerText, Color.DKGRAY);
    }

    private void showNotification(String body, int icon) {
        try {
            NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                Notification notification = buildNotification(body, icon);
                notificationManager.notify(NOTIFICATION_ID, notification);
                MyLog.i(TAG, "Notification: " + body);
            }
        } catch (Exception ex) {
            MyLog.e(TAG, ex);
        }
    }

    private void createNotificationChannels() {
        NotificationHelper.createChannels(this);
    }

    @Override
    public void onDestroy() {
        MyLog.i(TAG, "onDestroy");
        flag = false;
        try {
            revertToInitialState();
            stopForeground(true);
            stopSelf();
            if (dataUsageTimer != null) {
                dataUsageTimer.cancel();
            }
            if (bluetoothTimer != null) {
                bluetoothTimer.cancel();
            }
            if (dataUsageTask != null) {
                dataUsageTask.cancel();
            }
            if (bluetoothTask != null) {
                bluetoothTask.cancel();
            }
            final TelephonyManager telManager = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            if (telManager != null && myPhoneStateListener != null) {
                telManager.listen(myPhoneStateListener, LISTEN_NONE);
            }
            for (BroadcastReceiver registered : dynamicReceivers) {
                try {
                    unregisterReceiver(registered);
                } catch (IllegalArgumentException iae) {
                    MyLog.e(TAG, iae, false);
                }
            }
            dynamicReceivers.clear();
        } catch (Exception ex) {
            MyLog.e(TAG, ex);
        } finally {
            super.onDestroy();
        }
    }

    private void revertToInitialStateAsync() {
        updateLastAccess();
        serviceHelper.setWifiTethering(false, getDefaultWifiConfiguration(TetheringService.this, prefs));
        internetOn = initial3GStatus;
        serviceHelper.setMobileDataEnabled(initial3GStatus);
        serviceHelper.setBluetoothStatus(initialBluetoothStatus);
    }

    private void revertToInitialState() {
        if (prefs.getBoolean(RETURN_TO_PREV_STATE, false) && prefs.getBoolean(ACTIVATE_KEEP_SERVICE, true)) {
            internetOn = initial3GStatus;
            serviceHelper.setMobileDataEnabled(initial3GStatus);
            updateLastAccess();
            serviceHelper.setWifiTethering(initialTetheredStatus, getDefaultWifiConfiguration(TetheringService.this, prefs));
        }
        if (initialWifiStatus) {
            new Handler().postDelayed(new Runnable() {
                @Override
                public void run() {
                    serviceHelper.enableWifi();
                }
            }, 1000);
        }
        serviceHelper.setBluetoothStatus(initialBluetoothStatus);
    }

    private class TetheringServiceReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            if (!ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                MyLog.i(TAG, intent.getAction());
            }
            switch (intent.getAction()) {
                case SERVICE_ON:
                    if (!forceOff && !forceOn) {
                        break;
                    }
                    forceOff = false;
                    forceOn = false;
                    onService();
                    updateNotification();
                    break;
                case TETHERING:
                    // Correct order of execution: Turn OFF -> Turn ON -> Service ON -> ...
                    if (forceOn && !forceOff) {
                        // Turn OFF
                        forceOff = true;
                        forceOn = false;
                        blockForceInternet = false;
                        execute(TETHER_OFF);
                        execute(INTERNET_OFF);
                    } else if (!forceOff && !forceOn) {
                        // Turn ON
                        forceOn = true;
                        blockForceInternet = false;
                        execute(INTERNET_ON);
                        execute(TETHER_ON);
                    } else {
                        // Service ON
                        forceOff = false;
                        forceOn = false;
                        checkCellular();
                        onService();
                        showNotification("Service waits for activation signals", Color.DKGRAY);
                    }
                    updateNotification();
                    break;

                case WIDGET:
                    changeMobileState = intent.getExtras() != null && intent.getExtras().getBoolean("changeMobileState", false);
                    blockForceInternet = true;

                    if (serviceHelper.isTetheringWiFi()) {
                        forceOff = true;
                        forceOn = false;
                        execute(TETHER_OFF);
                    } else {
                        forceOn = true;
                        forceOff = false;
                        setStatus(Status.DEFAULT);
                        execute(TETHER_ON);
                    }

                    if (changeMobileState) {
                        forceInternetConnect();
                    }
                    break;

                case RESUME:
                    updateLastAccess();
                    connectedDeviceName = null;
                    if (Status.USB_ON.equals(previousStatus)) {
                        setStatus(previousStatus);
                        sendBroadcast(new Intent(USB_ON));
                    } else {
                        setStatus(previousStatus);
                        onService();
                        updateNotification();
                    }
                    break;

                case USB_ON:
                    if (!forceOff) {
                        if (prefs.getBoolean("usb.activate.on.connect", false)) {
                            execute(TETHER_ON, R.string.activate_tethering_usb_on);
                        }
                        if (prefs.getBoolean("usb.internet.force.on", false)) {
                            execute(INTERNET_ON, R.string.activate_internet_usb_on);
                        }
                        setStatus(Status.USB_ON);
                    }
                    break;

                case USB_OFF:
                    if (prefs.getBoolean("usb.deactivate.on.disconnect", false) || !usbConnection()) {
                        execute(TETHER_OFF, R.string.activate_tethering_usb_off);
                    }
                    if (prefs.getBoolean("usb.internet.force.off", false) || !usbConnection()) {
                        execute(INTERNET_OFF, R.string.activate_internet_usb_off);
                    }

                    break;

                case BT_STOP:
                    if (bluetoothTask != null) {
                        bluetoothTask.cancel();
                    }
                    if (bluetoothTimer != null) {
                        bluetoothTimer.cancel();
                    }
                    BluetoothAdapter btAdapter = BluetoothAdapter.getDefaultAdapter();
                    if (!initialBluetoothStatus && btAdapter != null) {
                        btAdapter.disable();
                    }
                    connectedDeviceName = null;
                    revertToInitialStateAsync();
                    if (serviceHelper.isTetheringWiFi()) {
                        execute(BLUETOOTH_INTERNET_TETHER_OFF);
                    }
                    break;

                case BT_CONNECTED:
                    if (!forceOff) {
                        connectedDeviceName = intent.getStringExtra("name");
                        setStatus(Status.BT);
                        execute(BLUETOOTH_INTERNET_TETHER_ON);
                    }
                    break;

                case BT_DISCONNECTED:
                    String deviceName = intent.getStringExtra("name");
                    if (connectedDeviceName != null && connectedDeviceName.equals(deviceName)) {
                        connectedDeviceName = null;
                    }
                    execute(BLUETOOTH_INTERNET_TETHER_OFF);
                    break;

                case BT_START_TASKSEARCH:
                    bluetoothTask = new BluetoothTimerTask(getApplicationContext());
                    bluetoothTimer = new Timer();
                    bluetoothTimer.schedule(bluetoothTask, 0, BT_TIMER_INTERVAL);
                    break;

                case BT_START_SEARCH:
                    new BluetoothTask(getApplicationContext(), connectedDeviceName).execute();
                    break;

                case TEMPERATURE_ABOVE_LIMIT:
                    if (serviceHelper.isTetheringWiFi()) {
                        execute(TEMP_TETHER_OFF);
                    }
                    break;

                case TEMPERATURE_BELOW_LIMIT:
                    if (status == Status.TEMPERATURE_OFF && !serviceHelper.isTetheringWiFi()) {
                        execute(TEMP_TETHER_ON);
                    }
                    break;

                case EVENT_TETHER_OFF:
                    onTetheringOff();
                    break;

                case EVENT_TETHER_ON:
                    onTetheringOn();
                    break;

                case EVENT_TETHER_FAILED:
                    tetheringProcessing = false;
                    MyLog.w(TAG, "WiFi AP reported failure; cleared tetheringProcessing lock");
                    break;

                case EVENT_MOBILE_OFF:
                    onMobileOff();
                    break;

                case EVENT_MOBILE_ON:
                    onMobileOn();
                    break;

                case EVENT_WIFI_OFF:
                    onWifiOff();
                    break;

                case EVENT_WIFI_ON:
                    onWifiOn();
                    updateNotification();
                    break;

                case TetherIntents.TETHER_ON:
                    execute(TETHER_ON);
                    break;

                case TetherIntents.TETHER_OFF:
                    execute(TETHER_OFF);
                    break;

                case TetherIntents.INTERNET_ON:
                    execute(INTERNET_ON);
                    break;

                case TetherIntents.INTERNET_OFF:
                    execute(INTERNET_OFF);
                    break;

                case CHANGE_CELL:
                    checkCellular();
                    //send Broadcast Intent to update Cellular on UI Component
                    sendBroadcast(new Intent(TetherIntents.CHANGE_CELL_FORM));
                    break;

                case ACTION_BATTERY_CHANGED:
                    if (prefs.getBoolean("usb.off.battery.lvl", false)) {
                        int declaredLevel = Utils.strToInt(prefs.getString("usb.off.battery.lvl.value", "15"), 15);
                        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                        if (level >= 0 && scale > 0) {
                            float currentLevel = 100f * level / scale;
                            boolean isConnected = serviceHelper.isPluggedToPower();

                            if (!isConnected && declaredLevel > currentLevel) {
                                sendBroadcast(new Intent(USB_OFF));
                            } else if ((status == Status.USB_ON) && declaredLevel <= currentLevel) {
                                onService();
                            }
                        }
                    }
                    break;

                case EXIT:
                    stopSelf();
                    break;
            }
        }

        private void forceInternetConnect() {
            if (forceOff) {
                execute(INTERNET_OFF);
            } else if (forceOn) {
                if (!allowRoaming()) {
                    showNotification(getString(R.string.roaming_service_disabled), R.drawable.app_off);
                    forceOff = true;
                    forceOn = false;
                } else {
                    execute(INTERNET_ON);
                }
            }
        }

    }

    private void onWifiOn() {
    }

    private void onWifiOff() {
    }

    private void onMobileOn() {
    }

    private void onMobileOff() {
    }

    private void onTetheringOn() {
        tetheringProcessing = false;
    }

    private void onTetheringOff() {
        tetheringProcessing = false;
        if (wifiWasEnabled && !serviceHelper.isWifiEnabled()) {
            new Handler().post(new Runnable() {
                @Override
                public void run() {
                    if (!serviceHelper.isTetheringWiFi()) {
                        serviceHelper.enableWifi();
                    }
                }
            });
        }
    }

    private void onService() {
        if (checkState(true) && !tetheringProcessing) {
            boolean tethering = serviceHelper.isTetheringWiFi();
            boolean mobileOn = serviceHelper.isConnectedToInternetThroughMobile();

            if (isActivated3G() && !mobileOn) {
                execute(INTERNET_ON);
            } else if (internetOn && !isActivated3G() && mobileOn) {
                execute(INTERNET_OFF);
            }

            if (isActivatedTethering() && !tethering) {
                execute(TETHER_ON);
            } else if (tethering && !isActivatedTethering()) {
                execute(TETHER_OFF);
            }
        }
    }

    private void execute(ServiceAction... serviceAction) {
        for (ServiceAction action : serviceAction) {
            execute(action, 0);
        }
    }

    private void execute(ServiceAction serviceAction, int msg) {
        boolean action = serviceAction.isOn();
        boolean showNotify = false;
        if (serviceAction.isInternet()) {
            if (internetAsyncTask(action)) {
                showNotify = true;
            }
        }
        if (serviceAction.isTethering()) {
            if (tetheringAsyncTask(action)) {
                showNotify = true;
            }
        }

        MyLog.i(TAG, "Execute action: " + serviceAction.toString());
        notify(serviceAction, msg, showNotify);
    }

    private void notify(ServiceAction serviceAction, int msg, boolean showNotify) {
        Status oldStatus = status;
        int id = 0;
        int icon = getNotificationIcon();
        switch (serviceAction) {
            case TETHER_ON:
                updateLastAccess();
                id = R.string.notification_tethering_restored;
                setStatus(Status.DEFAULT);
                break;
            case TETHER_OFF:
                id = R.string.notification_tethering_off;
                break;
            case INTERNET_ON:
                if (!Utils.isAirplaneModeOn(getApplicationContext()) && Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
                    updateLastAccess();
                    setStatus(Status.DEFAULT);
                    id = R.string.notification_internet_restored;
                }
                break;
            case INTERNET_OFF:
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
                    id = R.string.notification_internet_off;
                }
                break;
            case SCHEDULED_TETHER_ON:
                updateLastAccess();
                id = R.string.notification_scheduled_tethering_on;
                setStatus(Status.ACTIVATED_ON_SCHEDULE);
                break;
            case SCHEDULED_TETHER_OFF:
                id = R.string.notification_scheduled_tethering_off;
                setStatus(Status.DEACTIVATED_ON_SCHEDULE);
                break;
            case SCHEDULED_INTERNET_ON:
                updateLastAccess();
                id = R.string.notification_scheduled_internet_on;
                setStatus(Status.ACTIVATED_ON_SCHEDULE);
                break;
            case SCHEDULED_INTERNET_OFF:
                id = R.string.notification_scheduled_internet_off;
                setStatus(Status.DEACTIVATED_ON_SCHEDULE);
                break;
            case TETHER_IDLE_OFF:
                id = R.string.notification_idle_tethering_off;
                previousStatus = status;
                setStatus(Status.DEACTIVATED_ON_IDLE);
                break;
            case INTERNET_IDLE_OFF:
                id = R.string.notification_idle_internet_off;
                previousStatus = status;
                setStatus(Status.DEACTIVATED_ON_IDLE);
                break;
            case DATA_USAGE_EXCEED_LIMIT:
                id = R.string.notification_data_exceed_limit;
                setStatus(Status.DATA_USAGE_LIMIT_EXCEED);
                break;
            case BLUETOOTH_INTERNET_TETHER_ON:
                id = R.string.bluetooth_on;
                setStatus(Status.BT);
                break;
            case BLUETOOTH_INTERNET_TETHER_OFF:
                id = R.string.bluetooth_off;
                showNotify = true;
                setStatus(Status.DEFAULT);
                break;
            case CELL_INTERNET_TETHER_ON:
                id = R.string.cell_on;
                setStatus(Status.ACTIVATED_ON_CELL);
                break;
            case CELL_INTERNET_TETHER_OFF:
                id = R.string.cell_off;
                setStatus(Status.DEACTIVATED_ON_CELL);
                break;
            case TEMP_TETHER_OFF:
                id = R.string.temp_off;
                setStatus(Status.TEMPERATURE_OFF);
                break;
            case TEMP_TETHER_ON:
                id = R.string.temp_on;
                setStatus(Status.DEFAULT);
                break;
            default:
                MyLog.e(TAG, "Missing default notification!");
        }

        if (showNotify || !status.equals(oldStatus)) {
            if (msg != 0) {
                id = msg;
            }
            if (id > 0) {
                String text = getString(id);
                if (id == R.string.notification_tethering_restored) {
                    text += ": " + prefs.getString("default.wifi.network", "");
                } else if (id == R.string.bluetooth_on && connectedDeviceName != null) {
                    text += " (" + connectedDeviceName + ")";
                }
                showNotification(text, icon);
            }
        }
    }

    private void setStatus(Status status) {
        MyLog.d(TAG, "New status = " + status.name());
        previousStatus = this.status;
        this.status = status;
    }

    // Package-private test hooks
    void setServiceHelper(ServiceHelper serviceHelper) {
        this.serviceHelper = serviceHelper;
    }

    BroadcastReceiver getServiceReceiver() {
        return receiver;
    }

    void invokeOnService() {
        onService();
    }

    void invokeCheckCellular() {
        checkCellular();
    }

    void invokeExecute(ServiceAction action) {
        execute(action);
    }

    boolean isTetheringProcessing() {
        return tetheringProcessing;
    }

    boolean isForceOff() {
        return forceOff;
    }
}
