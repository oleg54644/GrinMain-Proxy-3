package com.grinmain.proxy.utils;

import com.grinmain.proxy.models.ProxyModel;
import java.net.InetSocketAddress;
import java.net.Socket;

public class PingChecker {
    public interface PingCallback {
        void onResult(long pingMs);
    }

    public static void ping(ProxyModel proxy, PingCallback callback) {
        new Thread(() -> {
            long start = System.currentTimeMillis();
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(proxy.getHost(), proxy.getPort()), 5000);
                long ping = System.currentTimeMillis() - start;
                callback.onResult(ping);
            } catch (Exception e) {
                callback.onResult(-1);
            }
        }).start();
    }

    public static void pingAll(java.util.List<ProxyModel> proxies, Runnable onDone) {
        new Thread(() -> {
            for (ProxyModel p : proxies) {
                long start = System.currentTimeMillis();
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress(p.getHost(), p.getPort()), 5000);
                    p.setPingMs(System.currentTimeMillis() - start);
                } catch (Exception e) {
                    p.setPingMs(-1);
                }
            }
            if (onDone != null) onDone.run();
        }).start();
    }
}
