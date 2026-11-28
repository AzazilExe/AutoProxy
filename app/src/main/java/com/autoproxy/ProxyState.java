package com.autoproxy;

public final class ProxyState {
    public static final String ACTION_STATE_CHANGED = "com.autoproxy.STATE_CHANGED";
    public static volatile boolean active;

    private ProxyState() {}
}
