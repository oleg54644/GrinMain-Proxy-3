package com.grinmain.proxy.utils;

import com.grinmain.proxy.models.ProxyModel;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class ServerFetcher {
    private static final String SERVER_URL = "http://45.128.204.171:6573/proxies";

    public interface FetchCallback {
        void onSuccess(List<ProxyModel> proxies);
        void onError(String error);
    }

    public static void fetchProxies(final FetchCallback callback) {
        new Thread(() -> {
            try {
                URL url = new URL(SERVER_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestMethod("GET");

                int code = conn.getResponseCode();
                if (code != 200) {
                    callback.onError("HTTP " + code);
                    return;
                }

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                reader.close();

                List<ProxyModel> proxies = parseProxies(sb.toString());
                callback.onSuccess(proxies);
            } catch (Exception e) {
                callback.onError(e.getMessage());
            }
        }).start();
    }

    private static List<ProxyModel> parseProxies(String json) {
        List<ProxyModel> list = new ArrayList<>();
        try {
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                JsonObject obj = arr.get(i).getAsJsonObject();
                String host = obj.get("host").getAsString();
                int port = obj.get("port").getAsInt();
                String user = obj.has("username") ? obj.get("username").getAsString() : "";
                String pass = obj.has("password") ? obj.get("password").getAsString() : "";
                list.add(new ProxyModel(i + 1, host, port, user, pass));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return list;
    }
}
