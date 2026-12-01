package phantom.launcher;

/** Coarse launch lifecycle used to keep buttons and cancellation in sync. */
public enum LaunchState {
    IDLE,
    PREPARING,
    STARTING,
    RUNNING,
    STOPPING
}
