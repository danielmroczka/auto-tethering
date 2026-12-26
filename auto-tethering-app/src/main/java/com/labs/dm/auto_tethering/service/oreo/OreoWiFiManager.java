package com.labs.dm.auto_tethering.service.oreo;

import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.RequiresApi;

import com.labs.dm.auto_tethering.MyLog;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

@RequiresApi(api = Build.VERSION_CODES.O)
public class OreoWiFiManager {

    /**
     * From {@link ConnectivityManager}
     */
    private static final int TETHERING_WIFI = 0;

    private static final String TAG = OreoWiFiManager.class.getSimpleName();

    private final Context mContext;

    public OreoWiFiManager(Context context) {
        this.mContext = context.getApplicationContext();
    }

    public boolean startTethering(OnStartTetheringCallback callback, Handler handler) {
        try {
            CallbackMaker cm = new CallbackMaker(mContext, callback);
            Class<?> systemCallbackClass = cm.getCallBackClass();
            if (systemCallbackClass == null) {
                MyLog.e(TAG, "Generated OnStartTetheringCallback class is null");
                notifyFailed(callback);
                return false;
            }

            Constructor<?> constructor = systemCallbackClass.getDeclaredConstructor(int.class);
            Object systemCallback = constructor.newInstance(0);

            ConnectivityManager manager = mContext.getSystemService(ConnectivityManager.class);
            if (manager == null) {
                MyLog.e(TAG, "ConnectivityManager is null");
                notifyFailed(callback);
                return false;
            }

            Class<?> callbackClass = Class.forName("android.net.ConnectivityManager$OnStartTetheringCallback");
            Method method = manager.getClass().getDeclaredMethod(
                    "startTethering", int.class, boolean.class, callbackClass, Handler.class);

            Handler effectiveHandler = handler != null ? handler : new Handler(Looper.getMainLooper());
            method.invoke(manager, TETHERING_WIFI, false, systemCallback, effectiveHandler);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            MyLog.e(TAG, e);
            notifyFailed(callback);
            return false;
        }
    }

    public boolean stopTethering() {
        ConnectivityManager manager = mContext.getSystemService(ConnectivityManager.class);
        if (manager == null) {
            MyLog.e(TAG, "ConnectivityManager is null");
            return false;
        }

        try {
            Method method = manager.getClass().getDeclaredMethod("stopTethering", int.class);
            method.invoke(manager, TETHERING_WIFI);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            MyLog.e(TAG, e);
            return false;
        }
    }

    private void notifyFailed(OnStartTetheringCallback callback) {
        if (callback != null) {
            callback.onTetheringFailed();
        }
    }
}
