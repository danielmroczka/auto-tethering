package com.labs.dm.auto_tethering.provider;

import com.labs.dm.auto_tethering.BuildConfig;
import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.Utils;
import com.labs.dm.auto_tethering.db.Cellular;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Resolves cellular tower coordinates using the OpenCellID API.
 */
public class GoogleGeoLocationProvider {

    private static final String TAG = "OpenCellIdProvider";
    private static final int TIMEOUT_MS = 5000;

    public void loadLocationFromService(Cellular item) {
        if (item == null) {
            return;
        }
        String apiKey = BuildConfig.OPEN_CELL_ID_API_KEY;
        if (apiKey == null || apiKey.trim().isEmpty()) {
            MyLog.w(TAG, "OPEN_CELL_ID_API_KEY is missing in api.key");
            return;
        }

        String requestUrl = String.format(
                "https://opencellid.org/cell/get?key=%s&mcc=%d&mnc=%d&lac=%d&cellid=%d&format=json",
                apiKey.trim(), item.getMcc(), item.getMnc(), item.getLac(), item.getCid()
        );

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(requestUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);

            InputStream inputStream = connection.getResponseCode() >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();

            if (inputStream != null) {
                String result = Utils.convertStreamToString(inputStream);
                inputStream.close();
                MyLog.d(TAG, result);

                JSONObject json = new JSONObject(result);
                if (json.has("lat") && json.has("lon")) {
                    item.setLat(json.getDouble("lat"));
                    item.setLon(json.getDouble("lon"));
                } else if (json.has("error")) {
                    MyLog.w(TAG, "OpenCellID error: " + json.optString("error"));
                }
            }
        } catch (IOException e) {
            MyLog.e(TAG, e);
        } catch (JSONException e) {
            MyLog.e(TAG, e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
