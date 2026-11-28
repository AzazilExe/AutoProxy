package com.autoproxy;

public final class ProxyState {
    public static final int STATE_OFF = 0;
    public static final int STATE_SEARCHING = 1;
    public static final int STATE_CONNECTED = 2;

    public static final String ACTION_STATE_CHANGED = "com.autoproxy.STATE_CHANGED";

    public static volatile int state = STATE_OFF;
    public static volatile String statusText = "OFF";
    public static volatile String activeProxy = "";

    private ProxyState() {}
}
