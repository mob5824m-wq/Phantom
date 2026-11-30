package com.phantom.client.module.modules.misc;

import com.phantom.client.gui.notification.NotificationManager;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;

/**
 * Master switch for {@link NotificationManager}. Toast rendering belongs to
 * the client GUI, so this module only enables or suppresses it.
 */
public final class NotificationsModule extends Module {
    private final BooleanSetting toasts = bool("Toasts", true, "Allow module-state toast notifications");

    public NotificationsModule() {
        super("Notifications", "Toggles HUD toast notifications", Category.MISC);
        toasts.addListener(value -> NotificationManager.ENABLED = isEnabled() && value);
    }

    @Override
    protected void onEnable() { NotificationManager.ENABLED = toasts.getValue(); }

    @Override
    protected void onDisable() { NotificationManager.ENABLED = false; }
}
