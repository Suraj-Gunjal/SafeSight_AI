package com.safesight.ai;

public class AlertDevice {
    public final String name;
    public final String address;
    public final long lastSeen;

    public AlertDevice(String name, String address, long lastSeen) {
        this.name = name;
        this.address = address;
        this.lastSeen = lastSeen;
    }
}
