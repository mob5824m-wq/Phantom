package com.phantom.client.gui.hud;

import com.phantom.client.PhantomClient;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

/** Built-in HUD element implementations. Compact, low-profile panels. */
public final class HudElements {
    private HudElements() {}

    /** Flat single-layer panel: subtle offset shadow, 5px radius, thin accent outline. */
    private static void panel(GuiGraphics g, HudElement element) {
        panel(g, element.getX(), element.getY(), element.getWidth(), element.getHeight(), element.getColor());
    }

    /** Panel drawn at explicit coordinates; for elements that follow gameplay state. */
    private static void panel(GuiGraphics g, int x, int y, int width, int height, int color) {
        Render2D.roundRect(g, x + 2, y + 2, width, height, 5, 0x55000000);
        Render2D.roundRect(g, x, y, width, height, 5, 0xB80F121B);
        Render2D.roundOutline(g, x, y, width, height, 5, 1, Render2D.withAlpha(color, 110));
    }

    public static final class Watermark extends HudElement {
        public Watermark() { super("Watermark", 8, 8, 116, 28); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            Render2D.roundRect(g, getX() + 5, getY() + 5, 17, 17, 5, getColor());
            Render2D.text(g, "P", getX() + 11, getY() + 9, tint(0xFFFFFFFF), false);
            Render2D.text(g, "PHANTOM", getX() + 28, getY() + 5, tint(0xFFF2F3F9), true);
            Render2D.text(g, "v" + PhantomClient.VERSION + " | " + PhantomClient.MODULES.enabledCount() + " on",
                    getX() + 28, getY() + 16, tint(Render2D.withAlpha(getColor(), 220)), false);
        }
    }

    public static final class Fps extends HudElement {
        public Fps() { super("FPS", 8, 42, 72, 20); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            Render2D.text(g, "FPS", getX() + 7, getY() + 6, tint(0xFF8A90A8), false);
            int fps = Minecraft.getInstance().getFps();
            Render2D.text(g, String.valueOf(fps), getX() + getWidth() - 7 - Render2D.textWidth(String.valueOf(fps)),
                    getY() + 6, tint(fps > 90 ? 0xFF7BE08B : fps > 50 ? getColor() : 0xFFFF7B7B), true);
        }
    }

    public static final class Ping extends HudElement {
        public Ping() { super("Ping", 8, 68, 84, 20); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            LocalPlayer player = Minecraft.getInstance().player;
            var info = player != null && player.connection != null
                    ? player.connection.getPlayerInfo(player.getUUID()) : null;
            int ping = info != null ? info.getLatency() : 0;
            Render2D.text(g, "PING", getX() + 7, getY() + 6, tint(0xFF8A90A8), false);
            String value = ping + " ms";
            Render2D.text(g, value, getX() + getWidth() - 7 - Render2D.textWidth(value), getY() + 6, tint(getColor()), true);
        }
    }

    public static final class Cps extends HudElement {
        public Cps() { super("CPS", 8, 94, 100, 30); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            HudManager hud = PhantomClient.hud();
            int left = hud == null ? 0 : hud.getLeftCps();
            int right = hud == null ? 0 : hud.getRightCps();
            Render2D.text(g, "CPS L/R", getX() + 7, getY() + 5, tint(0xFF8A90A8), false);
            Render2D.text(g, left + "/" + right + " (" + (left + right) + ")", getX() + 7, getY() + 16,
                    tint(getColor()), true);
        }
    }

    public static final class Coordinates extends HudElement {
        public Coordinates() { super("Coordinates", 8, 130, 156, 32); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return;
            Render2D.text(g, "XYZ", getX() + 7, getY() + 5, tint(0xFF8A90A8), false);
            Render2D.text(g, String.format("%.2f", player.getX()), getX() + 7, getY() + 17, tint(0xFFF0F1F7), false);
            Render2D.text(g, String.format("%.2f", player.getY()), getX() + 56, getY() + 17, tint(0xFFF0F1F7), false);
            Render2D.text(g, String.format("%.2f", player.getZ()), getX() + 104, getY() + 17, tint(0xFFF0F1F7), false);
        }
    }

    public static final class Keystrokes extends HudElement {
        public Keystrokes() { super("Keystrokes", 8, 168, 82, 57); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            long window = Mc.windowHandle();
            drawKey(g, getX() + 30, getY() + 5, "W", GLFW.glfwGetKey(window, GLFW.GLFW_KEY_W) == GLFW.GLFW_PRESS);
            drawKey(g, getX() + 5, getY() + 30, "A", GLFW.glfwGetKey(window, GLFW.GLFW_KEY_A) == GLFW.GLFW_PRESS);
            drawKey(g, getX() + 30, getY() + 30, "S", GLFW.glfwGetKey(window, GLFW.GLFW_KEY_S) == GLFW.GLFW_PRESS);
            drawKey(g, getX() + 55, getY() + 30, "D", GLFW.glfwGetKey(window, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS);
        }

        private void drawKey(GuiGraphics g, int x, int y, String label, boolean pressed) {
            Render2D.roundRect(g, x, y, 22, 22, 4, pressed ? getColor() : 0xFF262936);
            Render2D.centeredText(g, label, x + 11, y + 6, tint(pressed ? 0xFFFFFFFF : 0xFFB1B6CA), false);
        }
    }

    public static final class Armor extends HudElement {
        public Armor() { super("Armor", 8, 231, 118, 36); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return;
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (int i = 0; i < slots.length; i++) {
                ItemStack stack = player.getItemBySlot(slots[i]);
                int x = getX() + 6 + i * 27;
                Render2D.roundRect(g, x, getY() + 4, 24, 24, 4, 0xFF232633);
                if (!stack.isEmpty()) {
                    g.renderItem(stack, x + 4, getY() + 8);
                    if (stack.isDamageableItem()) {
                        float durability = 1.0F - stack.getDamageValue() / (float) Math.max(1, stack.getMaxDamage());
                        g.fill(x + 2, getY() + 29, x + 2 + (int) (20 * durability), getY() + 31,
                                durability > 0.4F ? getColor() : 0xFFFF6B6B);
                    }
                }
            }
        }
    }

    public static final class Potions extends HudElement {
        public Potions() { super("Potions", 8, 273, 150, 108); }

        @Override public void render(GuiGraphics g, float partialTick) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || player.getActiveEffects().isEmpty()) return;
            panel(g, this);
            int y = getY() + 6;
            for (MobEffectInstance effect : player.getActiveEffects()) {
                if (y + 14 > getY() + getHeight()) break;
                String label = effect.getEffect().value().getDisplayName().getString()
                        + (effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "");
                Render2D.text(g, label, getX() + 7, y, tint(effect.getEffect().value().getColor()), false);
                String duration = (effect.getDuration() / 20) + "s";
                Render2D.text(g, duration, getX() + getWidth() - 7 - Render2D.textWidth(duration), y,
                        tint(0xFF9BA1B8), false);
                y += 14;
            }
        }
    }

    /** JVM heap memory display: used / max, percentage, colour by pressure. */
    public static final class Memory extends HudElement {
        public Memory() { super("Memory", 8, 130, 110, 20); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            Runtime runtime = Runtime.getRuntime();
            long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
            long maxMb = runtime.maxMemory() / (1024L * 1024L);
            float pct = maxMb > 0 ? Math.min(100.0F, usedMb * 100.0F / maxMb) : 0.0F;
            String value = usedMb + "/" + maxMb + "MB " + Math.round(pct) + "%";
            int color = pct > 85.0F ? 0xFFFF7B7B : pct > 60.0F ? 0xFFFFC44D : getColor();
            Render2D.text(g, "MEM", getX() + 7, getY() + 6, tint(0xFF8A90A8), false);
            Render2D.text(g, value, getX() + getWidth() - 7 - Render2D.textWidth(value),
                    getY() + 6, tint(color), true);
        }
    }

    /** Simple north-up minimap: nearby players and living entities around the player. */
    public static final class Minimap extends HudElement {
        public Minimap() { super("Minimap", 8, 76, 96, 96); }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            Minecraft mc = Minecraft.getInstance();
            int px = getX(); int py = getY(); int w = getWidth(); int h = getHeight();
            int pad = 6;
            int innerX = px + pad, innerY = py + pad;
            int innerW = w - pad * 2, innerH = h - pad * 2;
            g.fill(innerX, innerY, innerX + innerW, innerY + innerH, 0x9905080C);
            int cx = innerX + innerW / 2, cy = innerY + innerH / 2;
            // Crosshairs + north marker; minimap is north-up.
            g.fill(cx - 1, innerY + 2, cx + 1, innerY + innerH - 2, 0x30FFFFFF);
            g.fill(innerX + 2, cy - 1, innerX + innerW - 2, cy + 1, 0x30FFFFFF);
            Render2D.text(g, "N", cx - 2, innerY + 1, tint(0xFFFFFFFF), false);

            if (mc.level == null || mc.player == null) return;
            double playerX = mc.player.getX(); double playerZ = mc.player.getZ();
            float range = 48.0F;
            float scale = Math.min(innerW, innerH) / 2.0F - 4;
            for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player) continue;
                int dotColor;
                if (e instanceof net.minecraft.world.entity.player.Player) dotColor = 0xFFFF6B6B;
                else if (e instanceof LivingEntity) dotColor = 0xFFFFC44D;
                else continue;
                double dx = e.getX() - playerX; double dz = e.getZ() - playerZ;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > range) continue;
                int ex = cx + (int) Math.round(dx / range * scale);
                int ey = cy + (int) Math.round(dz / range * scale);
                ex = Math.max(innerX, Math.min(innerX + innerW - 2, ex));
                ey = Math.max(innerY, Math.min(innerY + innerH - 2, ey));
                g.fill(ex - 1, ey - 1, ex + 1, ey + 1, tint(dotColor));
            }
            // Player at center + facing direction; MC yaw 0 = south(+z), 90 = west.
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, tint(getColor()));
            float yawRad = (float) Math.toRadians(mc.player.getYRot());
            int hx = cx + (int) Math.round(-Math.sin(yawRad) * 5);
            int hy = cy + (int) Math.round(Math.cos(yawRad) * 5);
            g.fill(hx, hy, hx + 1, hy + 1, tint(0xFFFFFFFF));
        }
    }

    public static final class ModuleList extends HudElement {
        public ModuleList() { super("ModuleList", 0, 8, 160, 180); }

        public ModuleList(int x, int y) { super("ModuleList", x, y, 160, 180); }

        @Override public void render(GuiGraphics g, float partialTick) {
            java.util.List<Module> modules = PhantomClient.MODULES.getVisibleModules();
            if (modules.isEmpty()) return;
            int y = getY();
            for (int i = 0; i < Math.min(modules.size(), getHeight() / 12); i++) {
                Module module = modules.get(i);
                String label = module.getName() + (module.getSettings().isEmpty() ? "" : "*");
                int x = getX() + getWidth() - Render2D.textWidth(label) - 5;
                Render2D.roundRect(g, x - 4, y, Render2D.textWidth(label) + 8, 12, 3, 0x9910131B);
                Render2D.text(g, label, x, y + 2, tint(Render2D.withAlpha(getColor(), 235)), false);
                y += 12;
            }
        }
    }

    public static final class Target extends HudElement {
        public Target() { super("Target", 0, 0, 150, 44); }

        @Override public void render(GuiGraphics g, float partialTick) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || Minecraft.getInstance().level == null) return;
            var hit = player.pick(5.0, partialTick, false);
            if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof LivingEntity living)) return;
            // Follow the crosshair transiently: the saved x/y layout must not be
            // overwritten by the follow position (that used to corrupt the layout).
            int px = Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2 - getWidth() / 2;
            int py = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2 + 32;
            panel(g, px, py, getWidth(), getHeight(), getColor());
            Render2D.text(g, living.getName().getString(), px + 7, py + 5, tint(0xFFF2F3F9), true);
            float health = living.getHealth();
            float max = living.getMaxHealth();
            g.fill(px + 7, py + 18, px + getWidth() - 7, py + 27, 0xFF2A2D3A);
            g.fill(px + 7, py + 18, px + 7 + (int) ((getWidth() - 14) * Math.max(0, health / max)), py + 27, getColor());
            Render2D.text(g, Math.round(health) + " / " + Math.round(max), px + 7, py + 31,
                    tint(0xFFAEB4C8), false);
            String distance = String.format("%.1f m", McDistance(player, living));
            Render2D.text(g, distance, px + getWidth() - 7 - Render2D.textWidth(distance), py + 31,
                    tint(0xFFAEB4C8), false);
        }

        private static double McDistance(LocalPlayer player, LivingEntity entity) {
            return player.distanceTo(entity);
        }
    }

    public static final class Session extends HudElement {
        private long start = System.currentTimeMillis();
        private int deaths;
        private boolean wasDead;

        public Session() { super("Session", 8, 387, 148, 30); }

        @Override public void tick(float delta) {
            LocalPlayer player = Minecraft.getInstance().player;
            boolean dead = player != null && player.isDeadOrDying();
            // Count the death once, on the falling edge into the dead state; ticking
            // used to increment ~20 times per second while the death screen was up.
            if (dead && !wasDead) deaths++;
            wasDead = dead;
        }

        @Override public void render(GuiGraphics g, float partialTick) {
            panel(g, this);
            long seconds = (System.currentTimeMillis() - start) / 1000L;
            String time = String.format("%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60);
            Render2D.text(g, "SESSION", getX() + 7, getY() + 5, tint(0xFF8A90A8), false);
            Render2D.text(g, time, getX() + 7, getY() + 16, tint(getColor()), true);
            Render2D.text(g, "Deaths: " + deaths, getX() + getWidth() - 7 - Render2D.textWidth("Deaths: " + deaths),
                    getY() + 16, tint(0xFFAEB4C8), false);
        }
    }
}
