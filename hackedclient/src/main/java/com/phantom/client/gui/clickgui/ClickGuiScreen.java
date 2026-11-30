package com.phantom.client.gui.clickgui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.phantom.client.PhantomClient;
import com.phantom.client.config.ConfigManager;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.*;
import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Phantom's ClickGUI: a dark, animated panel with category navigation, search,
 * module toggles and expandable settings widgets.
 */
public final class ClickGuiScreen extends Screen {
    private static final int PANEL_WIDTH = 700;
    private static final int PANEL_HEIGHT = 430;
    private static final int NAV_WIDTH = 116;
    private static final int HEADER_HEIGHT = 52;
    private static final int ROW_HEIGHT = 30;
    private static final int SETTINGS_WIDTH = 226;
    private static final int PROFILE_WIDTH = 424;
    private static final int PROFILE_HEIGHT = 356;

    private int panelX = 60;
    private int panelY = 60;
    private Category selected = Category.COMBAT;
    private String search = "";
    private boolean searchFocused;
    private String expandedModule;
    private final Map<String, Float> animation = new HashMap<>();
    private final Map<Object, Rect> widgetBounds = new HashMap<>();
    private int scroll;
    private float openAnimation;
    private float dragOffsetX;
    private float dragOffsetY;
    private boolean draggingPanel;
    private NumberSetting draggedSlider;
    private ColorSetting colorPicker;
    private boolean draggingColor;
    private Setting<?> keybindListening;
    private StringSetting textEditing;
    private int frameCount;

    // Profile manager overlay. Its hit targets are registered during render,
    // separately from widgetBounds (which is rebuilt every frame).
    private final List<OverlayTarget> overlayTargets = new ArrayList<>();
    private final List<String> profiles = new ArrayList<>();
    private final List<String> exports = new ArrayList<>();
    private Rect profilesButton;
    private boolean profilesOpen;
    private String profileName = "";
    private String selectedProfile;
    private String selectedExport;
    private int profileScroll;
    private int exportScroll;
    private String profileStatus = "";
    private float profileStatusTimer;

    private String keybindWarning = "";
    private float keybindWarningTimer;

    public ClickGuiScreen() {
        super(Component.literal("Phantom ClickGUI"));
    }

    public void open() {
        if (Minecraft.getInstance().screen != this) Minecraft.getInstance().setScreen(this);
    }

    public void openHudEditor() {
        if (PhantomClient.hud() != null) PhantomClient.hud().toggleEditor();
    }

    /** Consumes global key handling while the GUI is open; the screen already saw the key. */
    public boolean handleExternalKey(int key) {
        return Minecraft.getInstance().screen == this;
    }

    public void tick(float delta) {
        frameCount++;
        openAnimation = Math.min(1.0F, openAnimation + delta * 5.0F);
        for (Module module : PhantomClient.MODULES.getModules()) {
            float target = module.getName().equals(expandedModule) ? 1.0F : 0.0F;
            float current = animation.getOrDefault(module.getName(), 0.0F);
            animation.put(module.getName(), current + (target - current) * Math.min(1.0F, delta * 12.0F));
        }
        if (profileStatusTimer > 0) {
            profileStatusTimer -= delta;
            if (profileStatusTimer <= 0) profileStatus = "";
        }
        if (keybindWarningTimer > 0) {
            keybindWarningTimer -= delta;
            if (keybindWarningTimer <= 0) keybindWarning = "";
        }
    }

    @Override
    protected void init() {
        panelX = Math.max(0, Math.min(width - PANEL_WIDTH, panelX));
        panelY = Math.max(0, Math.min(height - PANEL_HEIGHT, panelY));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int theme = PhantomClient.config() == null ? 0xFF8B5CF6 : PhantomClient.config().getThemeColor();
        g.fill(0, 0, width, height, 0x8807070B);
        g.fill(0, 0, width, height, 0x33000000);

        int px = panelX;
        int py = panelY + (int) ((1.0F - openAnimation) * 26.0F);
        float scale = 0.94F + openAnimation * 0.06F;
        int w = (int) (PANEL_WIDTH * scale);
        int h = (int) (PANEL_HEIGHT * scale);

        g.pose().pushPose();
        g.pose().translate(px, py, 0.0);
        g.pose().scale(scale, scale, 1.0F);
        g.pose().translate(-px, -py, 0.0);

        Render2D.roundRect(g, px + 6, py + 10, w, h, 12, 0x88000000);
        Render2D.roundRect(g, px, py, w, h, 12, 0xFF12131A);
        Render2D.roundOutline(g, px, py, w, h, 12, 1, Render2D.withAlpha(theme, 150));
        Render2D.roundRect(g, px + 1, py + 1, w - 2, HEADER_HEIGHT - 1, 11, 0xFF191B26);
        g.fill(px + 1, py + HEADER_HEIGHT - 2, px + w - 1, py + HEADER_HEIGHT, Render2D.withAlpha(theme, 90));

        drawBrand(g, px, py, theme);
        drawSearch(g, px, py, w, theme, mouseX, mouseY);
        drawNavigation(g, px, py, h, theme, mouseX, mouseY);
        drawModuleList(g, px, py, w, h, theme, mouseX, mouseY);
        if (expandedModule != null) drawSettings(g, px, py, w, h, theme, mouseX, mouseY);
        drawFooter(g, px, py, w, h, theme);

        g.pose().popPose();
        if (colorPicker != null) drawColorPicker(g, mouseX, mouseY, theme);
        if (profilesOpen) drawProfileOverlay(g, theme, mouseX, mouseY);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawBrand(GuiGraphics g, int px, int py, int theme) {
        Render2D.roundRect(g, px + 14, py + 13, 26, 26, 8, theme);
        Render2D.text(g, "P", px + 22, py + 16, 0xFFFFFFFF, false);
        Render2D.text(g, "PHANTOM", px + 48, py + 14, 0xFFF4F4FA, true);
        Render2D.text(g, "CLIENT  v" + PhantomClient.VERSION, px + 49, py + 28, 0xFF8D93A8, false);
        Render2D.roundRect(g, px + PANEL_WIDTH - 32, py + 18, 18, 18, 6,
                Render2D.withAlpha(0xFFFF5E6E, 210));
        Render2D.text(g, "x", px + PANEL_WIDTH - 26, py + 18, 0xFFFFFFFF, false);
    }

    private void drawSearch(GuiGraphics g, int px, int py, int w, int theme, int mouseX, int mouseY) {
        int x = px + NAV_WIDTH + 12;
        int y = py + HEADER_HEIGHT + 10;
        int width = w - NAV_WIDTH - (expandedModule == null ? 24 : SETTINGS_WIDTH + 36);
        Render2D.roundRect(g, x, y, width, 26, 7, 0xFF1E202C);
        Render2D.roundOutline(g, x, y, width, 26, 7, 1,
                searchFocused ? theme : 0xFF343746);
        String value = search.isEmpty() ? "Search modules..." : search;
        int color = search.isEmpty() ? 0xFF6C7186 : 0xFFE7E9F3;
        Render2D.text(g, value, x + 9, y + 7, color, false);
        if (searchFocused && (frameCount / 20) % 2 == 0) {
            g.fill(x + 10 + Render2D.textWidth(value), y + 6, x + 11 + Render2D.textWidth(value), y + 19, theme);
        }
    }

    private void drawNavigation(GuiGraphics g, int px, int py, int h, int theme, int mouseX, int mouseY) {
        int x = px + 10;
        int y = py + HEADER_HEIGHT + 10;
        Render2D.roundRect(g, x, y, NAV_WIDTH - 8, h - HEADER_HEIGHT - 20, 9, 0xFF181A24);
        Render2D.text(g, "CATEGORIES", x + 12, y + 9, 0xFF6D728A, false);
        int row = y + 28;
        for (Category category : Category.values()) {
            boolean active = category == selected;
            boolean hover = Render2D.contains(x + 5, row - 4, mouseX, mouseY, NAV_WIDTH - 18, 28);
            if (active || hover) {
                Render2D.roundRect(g, x + 5, row - 4, NAV_WIDTH - 18, 28, 7,
                        active ? Render2D.withAlpha(theme, 190) : 0xFF242735);
            }
            g.fill(x + 11, row + 3, x + 14, row + 17, category.color());
            Render2D.text(g, category.displayName(), x + 21, row + 2, active ? 0xFFFFFFFF : 0xFFB7BCCE, false);
            String count = String.valueOf(PhantomClient.MODULES.getModules(category).size());
            Render2D.text(g, count, x + NAV_WIDTH - 30, row + 2, 0xFF6D728A, false);
            row += 31;
        }
        int footerY = y + h - HEADER_HEIGHT - 48;
        int buttonY = footerY - 36;
        boolean hover = Render2D.contains(x + 5, buttonY, mouseX, mouseY, NAV_WIDTH - 18, 26);
        Render2D.roundRect(g, x + 5, buttonY, NAV_WIDTH - 18, 26, 6,
                profilesOpen ? Render2D.withAlpha(theme, 190) : hover ? 0xFF2B2E3D : 0xFF212430);
        Render2D.text(g, "PROFILES", x + 12, buttonY + 7,
                profilesOpen ? 0xFFFFFFFF : 0xFFC3C7D8, true);
        profilesButton = new Rect(x + 5, buttonY, NAV_WIDTH - 18, 26);
        g.fill(x + 12, footerY, x + NAV_WIDTH - 20, footerY + 1, 0xFF2D3040);
        Render2D.text(g, "Enabled", x + 12, footerY + 8, 0xFF6D728A, false);
        Render2D.text(g, String.valueOf(PhantomClient.MODULES.enabledCount()), x + NAV_WIDTH - 32, footerY + 8, theme, false);
    }

    private List<Module> filteredModules() {
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Module> modules = PhantomClient.MODULES.getModules(selected);
        if (query.isEmpty()) return modules;
        return modules.stream()
                .filter(m -> m.getName().toLowerCase(Locale.ROOT).contains(query)
                        || m.getDescription().toLowerCase(Locale.ROOT).contains(query))
                .toList();
    }

    private void drawModuleList(GuiGraphics g, int px, int py, int w, int h, int theme, int mouseX, int mouseY) {
        int x = px + NAV_WIDTH + 12;
        int y = py + HEADER_HEIGHT + 44;
        int width = w - NAV_WIDTH - (expandedModule == null ? 24 : SETTINGS_WIDTH + 36);
        int height = h - HEADER_HEIGHT - 66;
        Render2D.roundRect(g, x, y - 6, width, height, 9, 0xFF151720);
        g.enableScissor(x + 2, y - 5, x + width - 2, y + height - 2);
        List<Module> modules = filteredModules();
        int maxScroll = Math.max(0, modules.size() * ROW_HEIGHT - height + 12);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        int rowY = y - scroll;
        for (Module module : modules) {
            if (rowY + ROW_HEIGHT >= y - 6 && rowY <= y + height) {
                boolean hover = Render2D.contains(x, rowY, mouseX, mouseY, width - 4, ROW_HEIGHT - 2);
                Render2D.roundRect(g, x + 3, rowY, width - 10, ROW_HEIGHT - 3, 7,
                        hover ? 0xFF232634 : 0xFF1B1D28);
                int accent = module.isEnabled() ? theme : 0xFF3B3E4F;
                Render2D.roundRect(g, x + 9, rowY + 7, 5, 13, 3, module.isEnabled() ? accent : 0xFF4B4F61);
                Render2D.text(g, module.getName(), x + 22, rowY + 7,
                        module.isEnabled() ? 0xFFF1F2F8 : 0xFFAEB3C4, true);
                if (hover) {
                    String hint = module.getDescription();
                    if (Render2D.textWidth(hint) > width - 130) hint = hint.substring(0, Math.max(0, width / 9)) + "...";
                    Render2D.text(g, hint, x + 22 + Render2D.textWidth(module.getName()) + 12, rowY + 8, 0xFF6F748C, false);
                }
                String state = module.isEnabled() ? "ON" : "OFF";
                Render2D.text(g, state, x + width - 42, rowY + 7, module.isEnabled() ? theme : 0xFF5B6075, false);
                String arrow = animation.getOrDefault(module.getName(), 0.0F) > 0.5F ? "-" : "+";
                Render2D.text(g, arrow, x + width - 18, rowY + 5, 0xFF8C93A9, false);
            }
            rowY += ROW_HEIGHT;
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int trackX = x + width - 4;
            int trackY = y;
            int trackHeight = height - 8;
            int thumb = Math.max(20, trackHeight * height / Math.max(1, modules.size() * ROW_HEIGHT));
            int thumbY = trackY + (int) ((trackHeight - thumb) * (scroll / (float) maxScroll));
            g.fill(trackX, trackY, trackX + 2, trackY + trackHeight, 0xFF2E3141);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumb, theme);
        }
    }

    private void drawSettings(GuiGraphics g, int px, int py, int w, int h, int theme, int mouseX, int mouseY) {
        widgetBounds.clear();
        Module module = PhantomClient.MODULES.getModule(expandedModule);
        if (module == null) return;
        float anim = animation.getOrDefault(module.getName(), 0.0F);
        int x = px + w - SETTINGS_WIDTH - 14 + (int) ((1.0F - anim) * 40.0F);
        int y = py + HEADER_HEIGHT + 10;
        int width = SETTINGS_WIDTH;
        int height = h - HEADER_HEIGHT - 20;
        Render2D.roundRect(g, x, y, width, height, 10, 0xFF1A1C27);
        Render2D.roundOutline(g, x, y, width, height, 10, 1, 0xFF2E3140);
        Render2D.text(g, module.getName().toUpperCase(Locale.ROOT), x + 12, y + 11, theme, true);
        Render2D.text(g, module.getCategory().displayName(), x + width - 12 - Render2D.textWidth(module.getCategory().displayName()),
                y + 11, 0xFF747A90, false);
        g.fill(x + 12, y + 26, x + width - 12, y + 27, 0xFF2B2E3C);

        boolean enabled = module.isEnabled();
        Render2D.roundRect(g, x + 12, y + 35, width - 24, 28, 7, 0xFF232634);
        Render2D.text(g, "Enabled", x + 21, y + 43, 0xFFE2E4EF, false);
        drawToggle(g, x + width - 52, y + 40, enabled, theme);
        widgetBounds.put(new ToggleRef(module), new Rect(x + width - 54, y + 38, 34, 20));

        int rowY = y + 74;
        for (Setting<?> setting : module.getSettings()) {
            Render2D.text(g, setting.getName(), x + 12, rowY, 0xFFC7CBDA, false);
            int controlY = rowY + 14;
            int controlWidth = width - 24;
            if (setting instanceof BooleanSetting booleanSetting) {
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, 0xFF232634);
                drawToggle(g, x + 12 + controlWidth - 30, controlY + 4, booleanSetting.getValue(), theme);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            } else if (setting instanceof NumberSetting numberSetting) {
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, 0xFF232634);
                float progress = numberSetting.normalized();
                Render2D.roundRect(g, x + 12, controlY, (int) (controlWidth * progress), 22, 6, Render2D.withAlpha(theme, 190));
                String display = numberSetting.isInteger() ? String.valueOf(numberSetting.getValue().intValue())
                        : String.format("%.2f", numberSetting.getValue());
                Render2D.centeredText(g, display, x + 12 + controlWidth / 2.0F, controlY + 5, 0xFFFFFFFF, false);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            } else if (setting instanceof ModeSetting modeSetting) {
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, 0xFF232634);
                Render2D.centeredText(g, modeSetting.getValue(), x + 12 + controlWidth / 2.0F, controlY + 5, 0xFFFFFFFF, false);
                Render2D.text(g, "<", x + 17, controlY + 5, 0xFF8D93A9, false);
                Render2D.text(g, ">", x + width - 24, controlY + 5, 0xFF8D93A9, false);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            } else if (setting instanceof ColorSetting colorSetting) {
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, 0xFF232634);
                Render2D.roundRect(g, x + 17, controlY + 4, 56, 14, 4, colorSetting.getValue());
                Render2D.roundOutline(g, x + 17, controlY + 4, 56, 14, 4, 1, 0xFFB8BCCB);
                Render2D.text(g, String.format("#%06X", colorSetting.rgb()), x + 81, controlY + 5, 0xFFD6D9E6, false);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            } else if (setting instanceof KeybindSetting keybindSetting) {
                boolean listening = setting == keybindListening;
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, listening ? theme : 0xFF232634);
                String label = listening ? "Press a key..." : keybindSetting.displayName();
                Render2D.centeredText(g, label, x + 12 + controlWidth / 2.0F, controlY + 5,
                        listening ? 0xFFFFFFFF : 0xFFD6D9E6, false);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            } else if (setting instanceof StringSetting stringSetting) {
                boolean editing = setting == textEditing;
                Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, editing ? theme : 0xFF232634);
                String value = stringSetting.getValue();
                String label = value.isEmpty() ? "Click to type..." : fitText(value, controlWidth - 14);
                Render2D.text(g, label, x + 18, controlY + 5,
                        editing ? 0xFFFFFFFF : value.isEmpty() ? 0xFF747A90 : 0xFFD6D9E6, false);
                widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
            }
            if (!setting.getDescription().isEmpty() && mouseY >= controlY && mouseY <= controlY + 22
                    && mouseX >= x + 12 && mouseX <= x + 12 + controlWidth) {
                g.renderTooltip(Minecraft.getInstance().font, Component.literal(setting.getDescription()), mouseX, mouseY + 18);
            }
            rowY += 43;
        }
        if (keybindWarningTimer > 0 && !keybindWarning.isEmpty()) {
            int warnY = y + height - 28;
            Render2D.roundRect(g, x + 12, warnY, width - 24, 20, 5, 0xCC4A1F2B);
            Render2D.centeredText(g, keybindWarning, x + 12 + (width - 24) / 2.0F, warnY + 4,
                    0xFFFFD9DE, false);
        }
    }

    private void drawToggle(GuiGraphics g, int x, int y, boolean on, int theme) {
        Render2D.roundRect(g, x, y, 30, 16, 8, on ? theme : 0xFF3A3D4D);
        Render2D.roundRect(g, on ? x + 16 : x + 2, y + 2, 12, 12, 6, 0xFFF5F5FA);
    }

    private void drawFooter(GuiGraphics g, int px, int py, int w, int h, int theme) {
        int y = py + h - 24;
        Render2D.text(g, "Left click: toggle  |  +: settings  |  Scroll: list  |  RShift: close",
                px + 18, y, 0xFF6F748A, false);
        Render2D.text(g, "PHANTOM // " + PhantomClient.MODULES.getModules().size() + " MODULES",
                px + w - 18 - Render2D.textWidth("PHANTOM // " + PhantomClient.MODULES.getModules().size() + " MODULES"),
                y, Render2D.withAlpha(theme, 200), false);
    }

    private void drawColorPicker(GuiGraphics g, int mouseX, int mouseY, int theme) {
        int x = panelX + PANEL_WIDTH - 250;
        int y = panelY + 300;
        Render2D.roundRect(g, x + 4, y + 4, 224, 112, 10, 0x99000000);
        Render2D.roundRect(g, x, y, 224, 112, 10, 0xFF1D1F2B);
        Render2D.roundOutline(g, x, y, 224, 112, 10, 1, theme);
        Render2D.text(g, "Color picker", x + 12, y + 8, 0xFFE7E9F3, false);
        for (int i = 0; i < 200; i++) {
            int c = Color.HSBtoRGB(i / 200.0F, 1.0F, 1.0F) | 0xFF000000;
            g.fill(x + 12 + i, y + 28, x + 13 + i, y + 42, c);
        }
        int hueX = x + 12 + (int) (200 * hue());
        g.fill(hueX - 1, y + 26, hueX + 1, y + 44, 0xFFFFFFFF);
        Render2D.text(g, "Alpha", x + 12, y + 52, 0xFF9BA0B5, false);
        g.fill(x + 58, y + 52, x + 212, y + 62, 0xFF2A2D3B);
        g.fill(x + 58, y + 52, x + 58 + (int) (154 * (colorPicker.alpha() / 255.0F)), y + 62, theme);
        Render2D.roundRect(g, x + 12, y + 72, 44, 24, 5, colorPicker.getValue());
        Render2D.text(g, String.format("#%08X", colorPicker.getValue()), x + 66, y + 78, 0xFFD6D9E6, false);
    }

    private float hue() {
        if (colorPicker == null) return 0;
        float[] hsb = Color.RGBtoHSB(colorPicker.red(), colorPicker.green(), colorPicker.blue(), null);
        return hsb[0];
    }

    /* ------------------------------------------------------------------ */
    /* Profile manager overlay                                             */
    /* ------------------------------------------------------------------ */

    private int overlayX() {
        return Math.max(4, Math.min(width - PROFILE_WIDTH - 4, panelX + 36));
    }

    private int overlayY() {
        return Math.max(4, Math.min(height - PROFILE_HEIGHT - 4, panelY + 36));
    }

    private void openProfiles() {
        profilesOpen = true;
        searchFocused = false;
        colorPicker = null;
        keybindListening = null;
        profileStatus = "";
        profileStatusTimer = 0;
        profileScroll = 0;
        exportScroll = 0;
        refreshProfiles();
        refreshExports();
    }

    private Path exportDirectory() {
        return PhantomClient.config().getDirectory().resolve("profiles").resolve("exports");
    }

    private String currentProfile() {
        ConfigManager config = PhantomClient.config();
        return config == null ? null : config.getCurrentProfile();
    }

    private void refreshProfiles() {
        profiles.clear();
        ConfigManager config = PhantomClient.config();
        if (config == null) {
            selectedProfile = null;
            return;
        }
        profiles.addAll(config.getProfiles());
        if (selectedProfile == null || !profiles.contains(selectedProfile)) {
            selectedProfile = profiles.contains(config.getCurrentProfile()) ? config.getCurrentProfile()
                    : profiles.isEmpty() ? null : profiles.get(0);
        }
        profileScroll = Math.max(0, Math.min(profileScroll, Math.max(0, profiles.size() - 6)));
    }

    private void refreshExports() {
        exports.clear();
        ConfigManager config = PhantomClient.config();
        if (config == null) {
            selectedExport = null;
            return;
        }
        try (var stream = Files.list(exportDirectory())) {
            stream.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(exports::add);
        } catch (Exception ignored) {
            // The exports directory may not exist yet.
        }
        if (!exports.contains(selectedExport)) selectedExport = exports.isEmpty() ? null : exports.get(0);
        exportScroll = Math.max(0, Math.min(exportScroll, Math.max(0, exports.size() - 2)));
    }

    private void setProfileStatus(String message) {
        profileStatus = message;
        profileStatusTimer = 2.6F;
    }

    private void drawProfileOverlay(GuiGraphics g, int theme, int mouseX, int mouseY) {
        overlayTargets.clear();
        int ox = overlayX();
        int oy = overlayY();
        g.fill(0, 0, width, height, 0x77000000);
        Render2D.roundRect(g, ox + 5, oy + 6, PROFILE_WIDTH, PROFILE_HEIGHT, 12, 0x88000000);
        Render2D.roundRect(g, ox, oy, PROFILE_WIDTH, PROFILE_HEIGHT, 12, 0xFF151720);
        Render2D.roundOutline(g, ox, oy, PROFILE_WIDTH, PROFILE_HEIGHT, 12, 1,
                Render2D.withAlpha(theme, 170));
        Render2D.text(g, "PROFILE MANAGER", ox + 14, oy + 12, theme, true);
        Render2D.roundRect(g, ox + PROFILE_WIDTH - 28, oy + 9, 18, 18, 6, 0xFF8B2D3A);
        Render2D.text(g, "x", ox + PROFILE_WIDTH - 22, oy + 10, 0xFFFFFFFF, false);
        overlayTargets.add(new OverlayTarget("close", -1, new Rect(ox + PROFILE_WIDTH - 30, oy + 7, 22, 22)));

        Render2D.text(g, "Name", ox + 14, oy + 42, 0xFF7D8399, false);
        int fieldY = oy + 58;
        Render2D.roundRect(g, ox + 14, fieldY, PROFILE_WIDTH - 28, 24, 6, 0xFF222531);
        Render2D.roundOutline(g, ox + 14, fieldY, PROFILE_WIDTH - 28, 24, 6, 1,
                Render2D.withAlpha(theme, 170));
        String name = profileName.isEmpty() ? "Type a profile name..." : profileName;
        Render2D.text(g, name, ox + 22, fieldY + 6,
                profileName.isEmpty() ? 0xFF6C7186 : 0xFFE7E9F3, false);
        if ((frameCount / 20) % 2 == 0) {
            int caret = ox + 22 + Render2D.textWidth(name);
            g.fill(caret, fieldY + 6, caret + 1, fieldY + 18, theme);
        }
        overlayTargets.add(new OverlayTarget("input", -1, new Rect(ox + 14, fieldY, PROFILE_WIDTH - 28, 24)));

        int rowH = 18;
        int listY = oy + 106;
        Render2D.text(g, "PROFILES", ox + 14, oy + 92, 0xFF6D728A, false);
        Render2D.roundRect(g, ox + 14, listY, PROFILE_WIDTH - 28, rowH * 6 + 4, 7, 0xFF1B1D28);
        g.enableScissor(ox + 15, listY + 1, ox + PROFILE_WIDTH - 15, listY + rowH * 6 + 3);
        String activeName = currentProfile();
        for (int i = 0; i < profiles.size(); i++) {
            int rowY = listY + 2 + (i - profileScroll) * rowH;
            if (rowY + rowH < listY || rowY > listY + rowH * 6) continue;
            String profile = profiles.get(i);
            boolean active = profile.equals(activeName);
            boolean selected = profile.equals(selectedProfile);
            if (active || selected) {
                Render2D.roundRect(g, ox + 17, rowY, PROFILE_WIDTH - 34, rowH, 4,
                        selected ? Render2D.withAlpha(theme, 95) : 0xFF272A38);
            }
            Render2D.text(g, profile, ox + 24, rowY + 3,
                    active ? theme : selected ? 0xFFFFFFFF : 0xFFB9BED0, false);
            if (active) Render2D.text(g, "active", ox + PROFILE_WIDTH - 62, rowY + 3, theme, false);
            overlayTargets.add(new OverlayTarget("profile", i,
                    new Rect(ox + 17, rowY, PROFILE_WIDTH - 34, rowH)));
        }
        g.disableScissor();

        int exportY = oy + 236;
        Render2D.text(g, "EXPORTS", ox + 14, oy + 222, 0xFF6D728A, false);
        Render2D.roundRect(g, ox + 14, exportY, PROFILE_WIDTH - 28, rowH * 2 + 4, 7, 0xFF1B1D28);
        g.enableScissor(ox + 15, exportY + 1, ox + PROFILE_WIDTH - 15, exportY + rowH * 2 + 3);
        for (int i = 0; i < exports.size(); i++) {
            int rowY = exportY + 2 + (i - exportScroll) * rowH;
            if (rowY + rowH < exportY || rowY > exportY + rowH * 2) continue;
            String file = exports.get(i);
            boolean selected = file.equals(selectedExport);
            if (selected) {
                Render2D.roundRect(g, ox + 17, rowY, PROFILE_WIDTH - 34, rowH, 4,
                        Render2D.withAlpha(theme, 80));
            }
            String label = file.substring(0, file.length() - 5);
            Render2D.text(g, label, ox + 24, rowY + 3, selected ? 0xFFFFFFFF : 0xFFB9BED0, false);
            overlayTargets.add(new OverlayTarget("export", i,
                    new Rect(ox + 17, rowY, PROFILE_WIDTH - 34, rowH)));
        }
        g.disableScissor();

        drawOverlayButton(g, ox + 14, oy + 280, "New", "new", theme, mouseX, mouseY);
        drawOverlayButton(g, ox + 148, oy + 280, "Rename", "rename", theme, mouseX, mouseY);
        drawOverlayButton(g, ox + 282, oy + 280, "Delete", "delete", theme, mouseX, mouseY);
        drawOverlayButton(g, ox + 14, oy + 308, "Activate", "activate", theme, mouseX, mouseY);
        drawOverlayButton(g, ox + 148, oy + 308, "Export", "export", theme, mouseX, mouseY);
        drawOverlayButton(g, ox + 282, oy + 308, "Import", "import", theme, mouseX, mouseY);

        String status = profileStatusTimer > 0 && !profileStatus.isEmpty()
                ? profileStatus : "Type a name, then choose an action.";
        Render2D.text(g, truncate(status, PROFILE_WIDTH - 28), ox + 14, oy + 338,
                profileStatusTimer > 0 ? 0xFFFFC2C8 : 0xFF6F748A, false);
    }

    private void drawOverlayButton(GuiGraphics g, int x, int y, String label, String id, int theme,
                                   int mouseX, int mouseY) {
        int width = 128;
        int height = 24;
        boolean hover = Render2D.contains(x, y, mouseX, mouseY, width, height);
        boolean primary = id.equals("new") || id.equals("activate");
        Render2D.roundRect(g, x, y, width, height, 6,
                primary ? Render2D.withAlpha(theme, hover ? 230 : 190)
                        : hover ? 0xFF303446 : 0xFF252835);
        Render2D.centeredText(g, label, x + width / 2.0F, y + 6, 0xFFF0F1F7, false);
        overlayTargets.add(new OverlayTarget(id, -1, new Rect(x, y, width, height)));
    }

    private static String truncate(String value, int maxWidth) {
        if (Render2D.textWidth(value) <= maxWidth) return value;
        String text = value;
        while (!text.isEmpty() && Render2D.textWidth(text + "...") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "...";
    }

    private boolean handleOverlayClick(int mx, int my) {
        for (int i = overlayTargets.size() - 1; i >= 0; i--) {
            OverlayTarget target = overlayTargets.get(i);
            if (!target.rect().contains(mx, my)) continue;
            switch (target.action()) {
                case "close" -> profilesOpen = false;
                case "input" -> { /* typing is already routed to the name buffer */ }
                case "profile" -> {
                    if (target.index() >= 0 && target.index() < profiles.size()) {
                        selectedProfile = profiles.get(target.index());
                    }
                }
                case "export" -> {
                    if (target.index() >= 0 && target.index() < exports.size()) {
                        selectedExport = exports.get(target.index());
                    }
                }
                default -> runProfileAction(target.action());
            }
            return true;
        }
        return false;
    }

    private void runProfileAction(String action) {
        ConfigManager config = PhantomClient.config();
        if (config == null) { setProfileStatus("Configuration unavailable"); return; }
        try {
            switch (action) {
                case "new" -> {
                    String name = profileName.trim();
                    config.createProfile(name);
                    config.save();
                    refreshProfiles();
                    selectedProfile = name.toLowerCase(Locale.ROOT);
                    profileName = "";
                    setProfileStatus("Created " + selectedProfile);
                }
                case "rename" -> {
                    if (selectedProfile == null) { setProfileStatus("Select a profile first"); return; }
                    String name = profileName.trim();
                    config.renameProfile(selectedProfile, name);
                    config.save();
                    refreshProfiles();
                    selectedProfile = name.toLowerCase(Locale.ROOT);
                    profileName = "";
                    setProfileStatus("Renamed to " + selectedProfile);
                }
                case "delete" -> {
                    if (selectedProfile == null) { setProfileStatus("Select a profile first"); return; }
                    String removed = selectedProfile;
                    config.deleteProfile(removed);
                    config.save();
                    refreshProfiles();
                    selectedProfile = profiles.contains(config.getCurrentProfile()) ? config.getCurrentProfile()
                            : profiles.isEmpty() ? null : profiles.get(0);
                    setProfileStatus("Deleted " + removed);
                }
                case "activate" -> {
                    if (selectedProfile == null) { setProfileStatus("Select a profile first"); return; }
                    config.setCurrentProfile(selectedProfile);
                    refreshProfiles();
                    setProfileStatus("Active: " + config.getCurrentProfile());
                }
                case "export" -> {
                    if (selectedProfile == null) { setProfileStatus("Select a profile first"); return; }
                    Path directory = exportDirectory();
                    Files.createDirectories(directory);
                    Path target = directory.resolve(selectedProfile + ".json");
                    config.exportProfile(selectedProfile, target);
                    refreshExports();
                    selectedExport = target.getFileName().toString();
                    setProfileStatus("Exported " + selectedExport);
                }
                case "import" -> {
                    if (selectedExport == null) { setProfileStatus("Select an export first"); return; }
                    String name = profileName.trim();
                    if (name.isEmpty()) name = selectedExport.substring(0, selectedExport.length() - 5);
                    String imported = config.importProfile(exportDirectory().resolve(selectedExport), name);
                    config.save();
                    refreshProfiles();
                    selectedProfile = imported;
                    profileName = "";
                    setProfileStatus("Imported " + imported);
                }
                default -> setProfileStatus("Unknown action");
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            setProfileStatus(e.getMessage() == null ? "Profile action failed" : e.getMessage());
        } catch (Exception e) {
            setProfileStatus("Profile action failed");
        }
    }

    private static String fitText(String value, int maxWidth) {
        if (Render2D.textWidth(value) <= maxWidth) return value;
        String trimmed = value;
        while (!trimmed.isEmpty() && Render2D.textWidth(trimmed + "...") > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private int settingsLeft() { return panelX + PANEL_WIDTH - SETTINGS_WIDTH - 14; }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        // A click elsewhere finishes text editing; string rows re-arm it below.
        textEditing = null;
        int mx = (int) mouseX;
        int my = (int) mouseY;
        int w = PANEL_WIDTH;
        int h = PANEL_HEIGHT;
        if (colorPicker != null) {
            if (mx >= panelX + PANEL_WIDTH - 250 && mx <= panelX + PANEL_WIDTH - 26
                    && my >= panelY + 300 && my <= panelY + 412) {
                if (my >= panelY + 328 && my <= panelY + 344) {
                    float newHue = Math.max(0.0F, Math.min(1.0F, (mx - (panelX + PANEL_WIDTH - 238)) / 200.0F));
                    int rgb = Color.HSBtoRGB(newHue, 1.0F, 1.0F) & 0xFFFFFF;
                    colorPicker.setComponents(colorPicker.alpha(), (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
                    draggingColor = true;
                } else if (my >= panelY + 352 && my <= panelY + 364 && mx >= panelX + PANEL_WIDTH - 192
                        && mx <= panelX + PANEL_WIDTH - 38) {
                    int alpha = (int) (255 * Math.max(0.0F, Math.min(1.0F,
                            (mx - (panelX + PANEL_WIDTH - 192)) / 154.0F)));
                    colorPicker.setComponents(alpha, colorPicker.red(), colorPicker.green(), colorPicker.blue());
                }
                return true;
            }
            colorPicker = null;
            return true;
        }
        if (profilesOpen) {
            handleOverlayClick(mx, my);
            return true;
        }
        if (profilesButton != null && profilesButton.contains(mx, my)) {
            openProfiles();
            return true;
        }
        if (mx >= panelX + w - 36 && mx <= panelX + w - 14 && my >= panelY + 14 && my <= panelY + 42) {
            onClose();
            return true;
        }
        if (my >= panelY && my <= panelY + HEADER_HEIGHT && mx >= panelX && mx <= panelX + w) {
            draggingPanel = true;
            dragOffsetX = (float) (mouseX - panelX);
            dragOffsetY = (float) (mouseY - panelY);
            return true;
        }
        int navX = panelX + 10;
        int navY = panelY + HEADER_HEIGHT + 10;
        if (mx >= navX && mx <= navX + NAV_WIDTH - 8 && my >= navY + 28 && my <= navY + 28 + Category.values().length * 31) {
            int index = (my - navY - 28) / 31;
            if (index >= 0 && index < Category.values().length) {
                selected = Category.values()[index];
                expandedModule = null;
                scroll = 0;
                return true;
            }
        }
        int searchX = panelX + NAV_WIDTH + 12;
        int searchY = panelY + HEADER_HEIGHT + 10;
        int searchWidth = w - NAV_WIDTH - (expandedModule == null ? 24 : SETTINGS_WIDTH + 36);
        if (mx >= searchX && mx <= searchX + searchWidth && my >= searchY && my <= searchY + 26) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        List<Module> modules = filteredModules();
        int listX = panelX + NAV_WIDTH + 12;
        int listY = panelY + HEADER_HEIGHT + 44;
        int listWidth = w - NAV_WIDTH - (expandedModule == null ? 24 : SETTINGS_WIDTH + 36);
        if (mx >= listX && mx <= listX + listWidth - 4 && my >= listY - 6 && my <= listY + h - HEADER_HEIGHT - 66) {
            int index = (my - listY + scroll) / ROW_HEIGHT;
            if (index >= 0 && index < modules.size()) {
                Module module = modules.get(index);
                int rowRight = listX + listWidth - 10;
                if (mx >= rowRight - 12) {
                    expandedModule = expandedModule != null && expandedModule.equals(module.getName()) ? null : module.getName();
                } else {
                    module.toggle();
                }
                return true;
            }
        }

        if (expandedModule != null && handleSettingClick(mx, my)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleSettingClick(int mx, int my) {
        Module module = PhantomClient.MODULES.getModule(expandedModule);
        if (module == null) return false;
        Rect toggle = widgetBounds.get(new ToggleRef(module));
        if (toggle != null && toggle.contains(mx, my)) { module.toggle(); return true; }
        for (Map.Entry<Object, Rect> entry : widgetBounds.entrySet()) {
            if (!(entry.getKey() instanceof Setting<?> setting)) continue;
            Rect rect = entry.getValue();
            if (!rect.contains(mx, my)) continue;
            if (setting instanceof BooleanSetting booleanSetting) {
                booleanSetting.toggle();
            } else if (setting instanceof NumberSetting numberSetting) {
                draggedSlider = numberSetting;
                updateSlider(numberSetting, mx, rect);
            } else if (setting instanceof ModeSetting modeSetting) {
                modeSetting.cycle(mx - rect.x() < rect.width() / 2 ? -1 : 1);
            } else if (setting instanceof ColorSetting colorSetting) {
                colorPicker = colorSetting;
            } else if (setting instanceof KeybindSetting) {
                keybindListening = setting;
            } else if (setting instanceof StringSetting stringSetting) {
                textEditing = stringSetting;
            }
            return true;
        }
        return false;
    }

    private void updateSlider(NumberSetting setting, int mouseX, Rect rect) {
        float t = Math.max(0.0F, Math.min(1.0F, (mouseX - rect.x()) / (float) rect.width()));
        double value = setting.min() + (setting.max() - setting.min()) * t;
        setting.setValue(value);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingPanel && button == 0) {
            panelX = (int) Math.max(0, Math.min(width - PANEL_WIDTH, mouseX - dragOffsetX));
            panelY = (int) Math.max(0, Math.min(height - PANEL_HEIGHT, mouseY - dragOffsetY));
            return true;
        }
        if (draggedSlider != null && button == 0) {
            Rect rect = widgetBounds.get(draggedSlider);
            if (rect != null) updateSlider(draggedSlider, (int) mouseX, rect);
            return true;
        }
        if (draggingColor && colorPicker != null) {
            float newHue = (float) Math.max(0.0, Math.min(1.0, (mouseX - (panelX + PANEL_WIDTH - 238)) / 200.0));
            int rgb = Color.HSBtoRGB(newHue, 1.0F, 1.0F) & 0xFFFFFF;
            colorPicker.setComponents(colorPicker.alpha(), (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingPanel = false;
        draggedSlider = null;
        draggingColor = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double amount) {
        if (profilesOpen) {
            int mx = (int) mouseX;
            int my = (int) mouseY;
            int ox = overlayX();
            int oy = overlayY();
            if (mx >= ox + 14 && mx <= ox + PROFILE_WIDTH - 14) {
                if (my >= oy + 106 && my <= oy + 106 + 18 * 6 + 4) {
                    profileScroll = Math.max(0, Math.min(profileScroll - (int) Math.signum(amount),
                            Math.max(0, profiles.size() - 6)));
                    return true;
                }
                if (my >= oy + 236 && my <= oy + 236 + 18 * 2 + 4) {
                    exportScroll = Math.max(0, Math.min(exportScroll - (int) Math.signum(amount),
                            Math.max(0, exports.size() - 2)));
                    return true;
                }
            }
            return true;
        }
        int listX = panelX + NAV_WIDTH + 12;
        int listY = panelY + HEADER_HEIGHT + 44;
        int listWidth = PANEL_WIDTH - NAV_WIDTH - 24;
        if (mouseX >= listX && mouseX <= listX + listWidth && mouseY >= listY && mouseY <= listY + PANEL_HEIGHT - HEADER_HEIGHT - 66) {
            scroll -= (int) (amount * ROW_HEIGHT);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, amount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (textEditing != null) { textEditing = null; return true; }
            if (profilesOpen) { profilesOpen = false; return true; }
            if (keybindListening != null) { keybindListening = null; return true; }
            if (colorPicker != null) { colorPicker = null; return true; }
            onClose();
            return true;
        }
        if (profilesOpen) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !profileName.isEmpty()) {
                profileName = profileName.substring(0, profileName.length() - 1);
            }
            return true;
        }
        if (textEditing != null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                String value = textEditing.getValue();
                if (!value.isEmpty()) textEditing.setValue(value.substring(0, value.length() - 1));
            }
            return true;
        }
        if (keybindListening instanceof KeybindSetting keybindSetting) {
            int key = keyCode == GLFW.GLFW_KEY_BACKSPACE ? -1 : keyCode;
            keybindSetting.setValue(key);
            keybindListening = null;
            if (key >= 0) {
                Module module = PhantomClient.MODULES.getModule(expandedModule);
                Module conflict = PhantomClient.MODULES.findKeyConflict(key, module);
                if (PhantomClient.MODULES.isReservedKey(key)) {
                    keybindWarning = "Reserved: GUI key";
                    keybindWarningTimer = 2.0F;
                } else if (conflict != null) {
                    keybindWarning = "Conflict: " + conflict.getName();
                    keybindWarningTimer = 2.0F;
                }
            }
            return true;
        }
        if (searchFocused && keyCode == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            scroll = 0;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (profilesOpen) {
            if (character >= ' ' && character != 127 && profileName.length() < 32) profileName += character;
            return true;
        }
        if (searchFocused && character >= ' ' && character != 127) {
            if (search.length() < 48) {
                search += character;
                scroll = 0;
            }
            return true;
        }
        if (textEditing != null) {
            if (character >= ' ' && character != 127) {
                textEditing.setValue(textEditing.getValue() + character);
            }
            return true;
        }
        return super.charTyped(character, modifiers);
    }

    @Override
    public void onClose() {
        saveState(new JsonObject());
        if (PhantomClient.config() != null) PhantomClient.config().save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public void saveState(JsonObject json) {
        json.addProperty("x", panelX);
        json.addProperty("y", panelY);
        json.addProperty("category", selected.name());
        json.addProperty("search", search);
        JsonObject expanded = new JsonObject();
        if (expandedModule != null) expanded.addProperty("module", expandedModule);
        json.add("expanded", expanded);
    }

    public void loadState(JsonObject json) {
        if (json == null) return;
        panelX = getInt(json, "x", panelX);
        panelY = getInt(json, "y", panelY);
        String category = getString(json, "category", selected.name());
        try { selected = Category.valueOf(category); } catch (IllegalArgumentException ignored) {}
        search = getString(json, "search", "");
        JsonElement expanded = json.get("expanded");
        if (expanded != null && expanded.isJsonObject()) expandedModule = getString(expanded.getAsJsonObject(), "module", null);
    }

    private static int getInt(JsonObject json, String key, int fallback) {
        try { return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : fallback; }
        catch (Exception e) { return fallback; }
    }

    private static String getString(JsonObject json, String key, String fallback) {
        try { return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback; }
        catch (Exception e) { return fallback; }
    }

    private record Rect(int x, int y, int width, int height) {
        boolean contains(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }

    /** A clickable region of the profile overlay, rebuilt every render frame. */
    private record OverlayTarget(String action, int index, Rect rect) {}

    /** Distinguishes the module power button from settings that share a name. */
    private record ToggleRef(Module module) {}
}
