package com.phantom.client.gui.notification;

import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.Deque;

/** Small stacked toast notifications used for module state changes. */
public final class NotificationManager {
    public static volatile boolean ENABLED = true;

    private static final int MAX_VISIBLE = 5;
    private final Deque<Notification> notifications = new ArrayDeque<>();
    private float animation;

    public void push(String title, String message, int color) {
        if (!ENABLED || title == null) return;
        notifications.addLast(new Notification(title, message == null ? "" : message, color));
        while (notifications.size() > MAX_VISIBLE) notifications.removeFirst();
    }

    public void tick(float delta) {
        animation = Math.min(1.0F, animation + delta * 6.0F);
        for (Notification notification : notifications) notification.life -= delta;
        while (!notifications.isEmpty() && notifications.peekFirst().life <= 0.0F) notifications.removeFirst();
    }

    public void render(GuiGraphics g) {
        if (!ENABLED || notifications.isEmpty()) return;
        int x = Minecraft.getInstance().getWindow().getGuiScaledWidth() - 214;
        int y = 18;
        for (Notification notification : notifications) {
            float alpha = Math.min(1.0F, notification.life * 2.0F) * animation;
            int panel = Render2D.withAlpha(0xFF141620, (int) (225 * alpha));
            Render2D.roundRect(g, x + 3, y + 3, 200, 42, 8, Render2D.withAlpha(0x88000000, (int) (150 * alpha)));
            Render2D.roundRect(g, x, y, 200, 42, 8, panel);
            Render2D.roundOutline(g, x, y, 200, 42, 8, 1,
                    Render2D.withAlpha(notification.color, (int) (220 * alpha)));
            g.fill(x, y, x + 4, y + 42, Render2D.withAlpha(notification.color, (int) (230 * alpha)));
            Render2D.text(g, notification.title, x + 12, y + 7,
                    Render2D.withAlpha(0xFFF2F3F8, (int) (255 * alpha)), true);
            Render2D.text(g, notification.message, x + 12, y + 21,
                    Render2D.withAlpha(0xFFA7ACC0, (int) (255 * alpha)), false);
            y += 49;
        }
    }

    public void clear() { notifications.clear(); }

    private static final class Notification {
        private final String title;
        private final String message;
        private final int color;
        private float life = 3.0F;

        private Notification(String title, String message, int color) {
            this.title = title;
            this.message = message;
            this.color = color;
        }
    }
}
