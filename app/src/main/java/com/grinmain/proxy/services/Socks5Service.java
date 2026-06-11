package com.grinmain.proxy.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import com.grinmain.proxy.R;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SOCKS5 proxy server that converts HTTP proxy to SOCKS5
 * Listens on local port 1080
 */
public class Socks5Service extends Service {
    private static final String TAG = "Socks5Service";
    public static final String CHANNEL_ID = "socks5_channel";
    public static final int SOCKS5_PORT = 1080;

    private ServerSocket serverSocket;
    private ExecutorService executor;
    private boolean running = false;

    // Upstream HTTP proxy settings
    private String upstreamHost = "";
    private int upstreamPort = 0;
    private String upstreamUser = "";
    private String upstreamPass = "";

    public static String ACTION_START = "com.grinmain.proxy.START_SOCKS5";
    public static String ACTION_STOP = "com.grinmain.proxy.STOP_SOCKS5";
    public static String EXTRA_HOST = "host";
    public static String EXTRA_PORT = "port";
    public static String EXTRA_USER = "user";
    public static String EXTRA_PASS = "pass";

    @Override
    public void onCreate() {
        super.onCreate();
        executor = Executors.newCachedThreadPool();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;

        String action = intent.getAction();
        if (ACTION_START.equals(action)) {
            upstreamHost = intent.getStringExtra(EXTRA_HOST);
            upstreamPort = intent.getIntExtra(EXTRA_PORT, 0);
            upstreamUser = intent.getStringExtra(EXTRA_USER);
            upstreamPass = intent.getStringExtra(EXTRA_PASS);
            startForeground(2, buildNotification("SOCKS5 активен на порту " + SOCKS5_PORT));
            startServer();
        } else if (ACTION_STOP.equals(action)) {
            stopServer();
            stopForeground(true);
            stopSelf();
        }
        return START_STICKY;
    }

    private void startServer() {
        if (running) return;
        running = true;
        executor.submit(() -> {
            try {
                serverSocket = new ServerSocket(SOCKS5_PORT);
                Log.d(TAG, "SOCKS5 listening on " + SOCKS5_PORT);
                while (running) {
                    try {
                        Socket client = serverSocket.accept();
                        executor.submit(() -> handleClient(client));
                    } catch (IOException e) {
                        if (running) Log.e(TAG, "Accept error", e);
                    }
                }
            } catch (IOException e) {
                Log.e(TAG, "Server start error", e);
            }
        });
    }

    private void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
    }

    /**
     * Handle a SOCKS5 client connection by converting it to HTTP CONNECT
     */
    private void handleClient(Socket client) {
        try {
            InputStream cin = client.getInputStream();
            OutputStream cout = client.getOutputStream();

            // SOCKS5 handshake
            int ver = cin.read();
            if (ver != 5) { client.close(); return; }
            int nmethods = cin.read();
            byte[] methods = new byte[nmethods];
            cin.read(methods);
            // Accept no-auth
            cout.write(new byte[]{5, 0});
            cout.flush();

            // Read request
            cin.read(); // ver
            int cmd = cin.read();
            cin.read(); // reserved
            int atyp = cin.read();

            String destHost;
            if (atyp == 1) { // IPv4
                byte[] addr = new byte[4];
                cin.read(addr);
                destHost = (addr[0] & 0xFF) + "." + (addr[1] & 0xFF) + "." + (addr[2] & 0xFF) + "." + (addr[3] & 0xFF);
            } else if (atyp == 3) { // Domain
                int len = cin.read();
                byte[] domain = new byte[len];
                cin.read(domain);
                destHost = new String(domain);
            } else {
                client.close(); return;
            }

            int destPort = (cin.read() << 8) | cin.read();

            if (cmd == 1) { // CONNECT
                // Connect to upstream HTTP proxy
                Socket upstream = new Socket();
                upstream.connect(new InetSocketAddress(upstreamHost, upstreamPort), 10000);

                // Send HTTP CONNECT
                StringBuilder httpConnect = new StringBuilder();
                httpConnect.append("CONNECT ").append(destHost).append(":").append(destPort).append(" HTTP/1.1\r\n");
                httpConnect.append("Host: ").append(destHost).append(":").append(destPort).append("\r\n");
                if (upstreamUser != null && !upstreamUser.isEmpty()) {
                    String creds = android.util.Base64.encodeToString(
                        (upstreamUser + ":" + upstreamPass).getBytes(), android.util.Base64.NO_WRAP);
                    httpConnect.append("Proxy-Authorization: Basic ").append(creds).append("\r\n");
                }
                httpConnect.append("\r\n");
                upstream.getOutputStream().write(httpConnect.toString().getBytes());
                upstream.getOutputStream().flush();

                // Read HTTP response
                InputStream uin = upstream.getInputStream();
                StringBuilder resp = new StringBuilder();
                int b, prev = 0;
                boolean done = false;
                while (!done && (b = uin.read()) != -1) {
                    resp.append((char) b);
                    if (prev == '\r' && b == '\n' && resp.toString().endsWith("\r\n\r\n")) done = true;
                    else if (resp.toString().endsWith("\r\n\r\n")) done = true;
                    prev = b;
                }

                if (resp.toString().contains("200")) {
                    // Success - send SOCKS5 success
                    cout.write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0});
                    cout.flush();
                    // Relay data
                    relay(client, upstream, cin, uin, cout, upstream.getOutputStream());
                } else {
                    cout.write(new byte[]{5, 5, 0, 1, 0, 0, 0, 0, 0, 0});
                    cout.flush();
                }
                upstream.close();
            }
            client.close();
        } catch (Exception e) {
            Log.e(TAG, "Client error", e);
            try { client.close(); } catch (IOException ignored) {}
        }
    }

    private void relay(Socket c1, Socket c2, InputStream i1, InputStream i2, OutputStream o1, OutputStream o2) {
        Thread t1 = new Thread(() -> pipe(i1, o2));
        Thread t2 = new Thread(() -> pipe(i2, o1));
        t1.start(); t2.start();
        try { t1.join(); t2.join(); } catch (InterruptedException ignored) {}
    }

    private void pipe(InputStream in, OutputStream out) {
        byte[] buf = new byte[8192];
        int n;
        try {
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {}
    }

    private Notification buildNotification(String text) {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GrinMain Proxy")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "SOCKS5 Service", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        stopServer();
        executor.shutdownNow();
        super.onDestroy();
    }
}
