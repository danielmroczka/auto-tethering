package com.labs.dm.auto_tethering.provider;

import com.labs.dm.auto_tethering.BuildConfig;
import com.labs.dm.auto_tethering.MyLog;
import com.labs.dm.auto_tethering.Utils;
import com.labs.dm.auto_tethering.db.Cellular;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Created by Daniel Mroczka on 03/10/2016.
 */
public class GoogleGeoLocationProvider {

    private final String url = "https://www.googleapis.com/geolocation/v1/geolocate?key=" + BuildConfig.GOOGLE_API_KEY;

    public void loadLocationFromService(Cellular item) {
        int timeout = 5000;
        HttpURLConnection connection = null;

        try {
            JSONObject root = buildJSON(item);
            byte[] payload = root.toString().getBytes(StandardCharsets.UTF_8);

            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

            try (OutputStream os = connection.getOutputStream()) {
                os.write(payload);
                os.flush();
            }

            InputStream inputStream = connection.getResponseCode() >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();

            if (inputStream != null) {
                String result = Utils.convertStreamToString(inputStream);
                MyLog.d("Load JSON", result);
                JSONObject json = new JSONObject(result);
                if (json.has("location")) {
                    item.setLon(json.getJSONObject("location").getDouble("lng"));
                    item.setLat(json.getJSONObject("location").getDouble("lat"));
                }
                inputStream.close();
            }
        } catch (IOException e) {
            MyLog.e("HttpRequest", e);
        } catch (JSONException e) {
            MyLog.e("JSONException", e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private JSONObject buildJSON(Cellular item) throws JSONException {
        JSONObject cell = new JSONObject();
        JSONArray root2 = new JSONArray();
        cell.put("cellId", item.getCid());
        cell.put("locationAreaCode", item.getLac());
        cell.put("mobileCountryCode", item.getMcc());
        cell.put("mobileNetworkCode", item.getMnc());
        root2.put(cell);
        JSONObject root = new JSONObject();
        root.put("cellTowers", root2);
        return root;
    }
}
