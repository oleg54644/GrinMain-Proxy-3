package com.grinmain.proxy.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.grinmain.proxy.models.ProxyModel;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ProxyStorage {
    private static final String PREF_NAME = "grinmain_proxies";
    private static final String KEY_PROXIES = "proxy_list";
    private static final String KEY_SELECTED = "selected_id";

    private SharedPreferences prefs;
    private Gson gson;

    public ProxyStorage(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        gson = new Gson();
    }

    public void saveProxies(List<ProxyModel> list) {
        prefs.edit().putString(KEY_PROXIES, gson.toJson(list)).apply();
    }

    public List<ProxyModel> loadProxies() {
        String json = prefs.getString(KEY_PROXIES, null);
        if (json == null) return new ArrayList<>();
        Type type = new TypeToken<List<ProxyModel>>(){}.getType();
        List<ProxyModel> list = gson.fromJson(json, type);
        return list != null ? list : new ArrayList<>();
    }

    public void saveSelectedId(int id) {
        prefs.edit().putInt(KEY_SELECTED, id).apply();
    }

    public int getSelectedId() {
        return prefs.getInt(KEY_SELECTED, -1);
    }
}
