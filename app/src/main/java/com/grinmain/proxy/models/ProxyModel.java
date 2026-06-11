package com.grinmain.proxy.models;

public class ProxyModel {
    private int id;
    private String host;
    private int port;
    private String username;
    private String password;
    private long pingMs = -1;
    private boolean selected = false;
    private boolean pinging = false;

    public ProxyModel(int id, String host, int port, String username, String password) {
        this.id = id; this.host = host; this.port = port;
        this.username = username; this.password = password;
    }

    public int getId() { return id; }
    public String getHost() { return host; }
    public int getPort() { return port; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public long getPingMs() { return pingMs; }
    public void setPingMs(long p) { this.pingMs = p; }
    public boolean isSelected() { return selected; }
    public void setSelected(boolean s) { this.selected = s; }
    public boolean isPinging() { return pinging; }
    public void setPinging(boolean p) { this.pinging = p; }
    public String getPingDisplay() {
        if (pinging) return "Проверка...";
        if (pingMs < 0) return "Нажмите пинг";
        return pingMs + " мс";
    }
}
