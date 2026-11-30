package com.phantom.client.util;

/** Millisecond cooldown helper. */
public final class TickTimer {
    private long last;

    public TickTimer() { reset(); }

    public boolean elapsed(long milliseconds) {
        return System.currentTimeMillis() - last >= milliseconds;
    }

    public boolean tryUse(long milliseconds) {
        if (!elapsed(milliseconds)) return false;
        reset();
        return true;
    }

    public void reset() { last = System.currentTimeMillis(); }

    public long remaining(long milliseconds) { return Math.max(0L, milliseconds - (System.currentTimeMillis() - last)); }
}
