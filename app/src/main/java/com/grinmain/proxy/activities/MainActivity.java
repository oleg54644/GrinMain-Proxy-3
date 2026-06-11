package com.grinmain.proxy.activities;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.grinmain.proxy.R;
import com.grinmain.proxy.adapters.ProxyAdapter;
import com.grinmain.proxy.models.ProxyModel;
import com.grinmain.proxy.services.ProxyService;
import com.grinmain.proxy.services.Socks5Service;
import com.grinmain.proxy.utils.PingChecker;
import com.grinmain.proxy.utils.ProxyStorage;
import com.grinmain.proxy.utils.ServerFetcher;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements ProxyAdapter.OnProxyAction {

    private Button btnToggle, btnRefresh;
    private TextView tvStatus, tvPing, tvProxyCount, tvPort;
    private RecyclerView recyclerProxies;

    private ProxyAdapter adapter;
    private List<ProxyModel> proxyList = new ArrayList<>();
    private ProxyStorage storage;

    private boolean isConnected = false;
    private int selectedProxyIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        storage = new ProxyStorage(this);

        // Init views
        btnToggle = findViewById(R.id.btnToggle);
        btnRefresh = findViewById(R.id.btnRefresh);
        tvStatus = findViewById(R.id.tvStatus);
        tvPing = findViewById(R.id.tvPing);
        tvProxyCount = findViewById(R.id.tvProxyCount);
        tvPort = findViewById(R.id.tvPort);
        recyclerProxies = findViewById(R.id.recyclerProxies);

        // Setup RecyclerView
        adapter = new ProxyAdapter(this, proxyList, this);
        recyclerProxies.setLayoutManager(new LinearLayoutManager(this));
        recyclerProxies.setAdapter(adapter);

        // Load saved proxies
        proxyList = storage.loadProxies();
        adapter.setProxies(proxyList);
        tvProxyCount.setText(String.valueOf(proxyList.size()));

        // Restore selected
        int savedId = storage.getSelectedId();
        if (savedId >= 0 && savedId < proxyList.size()) {
            selectedProxyIndex = savedId;
            adapter.setSelectedPosition(savedId);
        }

        // Button listeners
        btnToggle.setOnClickListener(v -> toggleProxy());
        btnRefresh.setOnClickListener(v -> fetchFromServer());

        // Start background service
        startProxyService();

        // Auto-fetch on first start
        if (proxyList.isEmpty()) {
            fetchFromServer();
        }
    }

    private void toggleProxy() {
        if (!isConnected) {
            if (selectedProxyIndex < 0) {
                Toast.makeText(this, "Выберите прокси из списка", Toast.LENGTH_SHORT).show();
                return;
            }
            connectProxy();
        } else {
            disconnectProxy();
        }
    }

    private void connectProxy() {
        ProxyModel proxy = proxyList.get(selectedProxyIndex);

        Intent intent = new Intent(this, Socks5Service.class);
        intent.setAction(Socks5Service.ACTION_START);
        intent.putExtra(Socks5Service.EXTRA_HOST, proxy.getHost());
        intent.putExtra(Socks5Service.EXTRA_PORT, proxy.getPort());
        intent.putExtra(Socks5Service.EXTRA_USER, proxy.getUsername());
        intent.putExtra(Socks5Service.EXTRA_PASS, proxy.getPassword());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }

        isConnected = true;
        updateUI();
    }

    private void disconnectProxy() {
        Intent intent = new Intent(this, Socks5Service.class);
        intent.setAction(Socks5Service.ACTION_STOP);
        startService(intent);

        isConnected = false;
        updateUI();
    }

    private void updateUI() {
        if (isConnected) {
            btnToggle.setText("ОТКЛЮЧИТЬ");
            btnToggle.setBackgroundResource(R.drawable.btn_power_on);
            tvStatus.setText("ПОДКЛЮЧЕНО");
            tvStatus.setTextColor(getResources().getColor(R.color.colorOnline));
            tvPort.setText("1080");
            if (selectedProxyIndex >= 0) {
                long ping = proxyList.get(selectedProxyIndex).getPingMs();
                tvPing.setText(ping > 0 ? ping + " мс" : "—");
            }
        } else {
            btnToggle.setText("ВКЛЮЧИТЬ");
            btnToggle.setBackgroundResource(R.drawable.btn_power_off);
            tvStatus.setText("ОТКЛЮЧЕНО");
            tvStatus.setTextColor(getResources().getColor(R.color.colorOffline));
            tvPing.setText("—");
            tvPort.setText("1080");
        }
    }

    private void fetchFromServer() {
        btnRefresh.setEnabled(false);
        btnRefresh.setText("↻ ЗАГРУЗКА...");
        Toast.makeText(this, "Загрузка прокси с сервера...", Toast.LENGTH_SHORT).show();

        ServerFetcher.fetchProxies(new ServerFetcher.FetchCallback() {
            @Override
            public void onSuccess(List<ProxyModel> proxies) {
                runOnUiThread(() -> {
                    proxyList = proxies;
                    adapter.setProxies(proxyList);
                    storage.saveProxies(proxyList);
                    tvProxyCount.setText(String.valueOf(proxyList.size()));
                    btnRefresh.setEnabled(true);
                    btnRefresh.setText("↻ ОБНОВИТЬ");
                    Toast.makeText(MainActivity.this,
                        "Загружено " + proxies.size() + " прокси", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    btnRefresh.setEnabled(true);
                    btnRefresh.setText("↻ ОБНОВИТЬ");
                    Toast.makeText(MainActivity.this,
                        "Ошибка: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void startProxyService() {
        Intent intent = new Intent(this, ProxyService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    @Override
    public void onPing(int position) {
        ProxyModel proxy = proxyList.get(position);
        proxy.setPinging(true);
        adapter.notifyItemChanged(position);

        PingChecker.ping(proxy, pingMs -> runOnUiThread(() -> {
            proxy.setPingMs(pingMs);
            proxy.setPinging(false);
            adapter.notifyItemChanged(position);
            if (position == selectedProxyIndex && isConnected) {
                tvPing.setText(pingMs > 0 ? pingMs + " мс" : "Недоступен");
            }
        }));
    }

    @Override
    public void onSelect(int position) {
        selectedProxyIndex = position;
        adapter.setSelectedPosition(position);
        storage.saveSelectedId(position);

        if (isConnected) {
            disconnectProxy();
            connectProxy();
        }
        Toast.makeText(this, "Прокси #" + (position + 1) + " выбран", Toast.LENGTH_SHORT).show();
    }
}
