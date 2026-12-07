package com.phantom.client.gui.clickgui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.phantom.client.PhantomClient;
import com.phantom.client.config.ConfigManager;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.*;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Phantom's ClickGUI: a dark, animated panel with category navigation, search,
 * module toggles and expandable settings widgets.
 */
public final class ClickGuiScreen extends PhantomScreen {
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
    private float scroll;
    private float scrollTarget;
    private float settingsScroll;
    private float settingsScrollTarget;
    private float openAnimation;
    private float dragOffsetX;
    private float dragOffsetY;
    private boolean draggingPanel;
    private NumberSetting draggedSlider;
    private ColorSetting colorPicker;
    private boolean draggingColor;
    private Setting<?> keybindListening;
    private Module keybindModule;
    private StringSetting textEditing;
    private int frameCount;

    // Ore block picker (opened from XRay's Block Filter setting).
    private boolean blockPickerOpen;
    private StringSetting blockPickerSetting;
    private String blockPickerQuery = "";
    private int blockPickerScroll;
    private final List<String> blockPickerEntries = new ArrayList<>();
    private final Set<String> blockPickerSelected = new LinkedHashSet<>();
    private Rect blockPickerPanel;
    private Rect blockPickerSearch;
    private Rect blockPickerList;
    private Rect blockPickerDone;
    private Rect blockPickerAll;
    private Rect blockPickerCancel;
    private Rect blockPickerClose;

    // Profile manager overlay. Its hit targets are registered during render,
    // separately from widgetBounds (which is rebuilt every frame).
    private final List<OverlayTarget> overlayTargets = new ArrayList<>();
    private final List<String> profiles = new ArrayList<>();
    private final List<String> exports = new ArrayList<>();
    private Rect profilesButton;
    private boolean profilesOpen;
    private boolean keybindsOpen;
    private int globalKeybindEditing = -1;
    private Rect keybindsButton;
    private final List<OverlayTarget> keybindTargets = new ArrayList<>();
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
        // Smoothly ease scrolling so the wheel feels natural rather than jumping a whole row.
        float ease = Math.min(1.0F, delta * 20.0F);
        scroll += (scrollTarget - scroll) * ease;
        settingsScroll += (settingsScrollTarget - settingsScroll) * ease;
        if (Math.abs(scrollTarget - scroll) < 0.05F) scroll = scrollTarget;
        if (Math.abs(settingsScrollTarget - settingsScroll) < 0.05F) settingsScroll = settingsScrollTarget;
    }

    @Override
    protected void init() {
        panelX = Math.max(0, Math.min(width - PANEL_WIDTH, panelX));
        panelY = Math.max(0, Math.min(height - PANEL_HEIGHT, panelY));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Vanilla applies its gaussian blur + dark menu background inside super.render().
        // It must run BEFORE the panel is drawn, otherwise the post-effect blurs the
        // whole panel (selectors and keybind boxes end up smeared every frame).
        super.render(g, mouseX, mouseY, delta);
        int theme = PhantomClient.config() == null ? 0xFF8B5CF6 : PhantomClient.config().getThemeColor();
        g.fill(0, 0, width, height, 0x8807070B);
        g.fill(0, 0, width, height, 0x33000000);

        int px = panelX;
        int py = panelY + (int) ((1.0F - openAnimation) * 26.0F);
        int w = PANEL_WIDTH;
        int h = PANEL_HEIGHT;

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
        if (colorPicker != null) drawColorPicker(g, mouseX, mouseY, theme);
        if (profilesOpen) drawProfileOverlay(g, theme, mouseX, mouseY);
        if (keybindsOpen) drawKeybindsOverlay(g, theme, mouseX, mouseY);
        if (blockPickerOpen) drawBlockPicker(g, theme, mouseX, mouseY);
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
        String value = search.isEmpty() ? "Search modules and settings..." : search;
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
        int keybindY = buttonY - 32;
        boolean keybindHover = Render2D.contains(x + 5, keybindY, mouseX, mouseY, NAV_WIDTH - 18, 26);
        Render2D.roundRect(g, x + 5, keybindY, NAV_WIDTH - 18, 26, 6,
                keybindsOpen ? Render2D.withAlpha(theme, 190) : keybindHover ? 0xFF2B2E3D : 0xFF212430);
        Render2D.text(g, "KEYBINDS", x + 12, keybindY + 7,
                keybindsOpen ? 0xFFFFFFFF : 0xFFC3C7D8, true);
        keybindsButton = new Rect(x + 5, keybindY, NAV_WIDTH - 18, 26);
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
                        || m.getDescription().toLowerCase(Locale.ROOT).contains(query)
                        || m.getSettings().stream().anyMatch(settingMatches(query)))
                .toList();
    }

    /** Settings visible inside an expanded module: filtered by the current search query. */
    private List<Setting<?>> filteredSettings(Module module) {
        String query = search.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return module.getSettings();
        // If the query matched the module itself (name/description), show all of its settings.
        if (module.getName().toLowerCase(Locale.ROOT).contains(query)
                || module.getDescription().toLowerCase(Locale.ROOT).contains(query)) return module.getSettings();
        return module.getSettings().stream().filter(settingMatches(query)).toList();
    }

    /** Predicate matching a setting's name or description against a lower-cased query. */
    private static java.util.function.Predicate<Setting<?>> settingMatches(String query) {
        return setting -> setting.getName().toLowerCase(Locale.ROOT).contains(query)
                || setting.getDescription().toLowerCase(Locale.ROOT).contains(query);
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
        scroll = Math.max(0.0F, Math.min(scroll, maxScroll));
        scrollTarget = Math.max(0.0F, Math.min(scrollTarget, maxScroll));
        int rowY = y - Math.round(scroll);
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
                String key = keyLabel(module.getKeybind());
                int stateX = x + width - 42;
                if (!"None".equals(key)) {
                    Render2D.text(g, key, x + width - 20 - Render2D.textWidth(key), rowY + 17, 0xFF6F748C, false);
                }
                String state = module.isEnabled() ? "ON" : "OFF";
                Render2D.text(g, state, stateX, rowY + 7, module.isEnabled() ? theme : 0xFF5B6075, false);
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

        // Reset-to-defaults: restores every setting of this module to its original value.
        int resetY = y + 68;
        Render2D.roundRect(g, x + 12, resetY, width - 24, 22, 6, 0xFF232634);
        Render2D.roundOutline(g, x + 12, resetY, width - 24, 22, 6, 1, 0xFF343849);
        Render2D.centeredText(g, "Reset to defaults", x + width / 2.0F, resetY + 5, 0xFFD6D9E6, false);
        widgetBounds.put(new ResetRef(module), new Rect(x + 12, resetY, width - 24, 22));

        int listTop = y + 96;
        int listBottom = y + height - 8;
        int rowHeight = 43;
        List<Setting<?>> shownSettings = filteredSettings(module);
        int contentHeight = rowHeight * (shownSettings.size() + 1) + 8;
        int maxScroll = Math.max(0, contentHeight - (listBottom - listTop));
        settingsScroll = Math.max(0.0F, Math.min(settingsScroll, maxScroll));
        settingsScrollTarget = Math.max(0.0F, Math.min(settingsScrollTarget, maxScroll));

        String tooltip = null;
        g.enableScissor(x + 1, listTop, x + width - 1, listBottom);
        int rowY = listTop - Math.round(settingsScroll);

        // Module keybind: a per-module "macro" that can be rebound from here.
        if (rowY + 14 >= listTop && rowY + 36 <= listBottom) {
            drawKeybindRow(g, module, x, rowY, width, theme);
        }
        rowY += rowHeight;

        for (Setting<?> setting : shownSettings) {
            boolean visible = rowY + 14 >= listTop && rowY + 36 <= listBottom;
            if (visible) {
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
                    boolean isBlockFilter = isBlockFilterSetting(stringSetting);
                    boolean editing = setting == textEditing && !isBlockFilter;
                    Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, editing ? theme : 0xFF232634);
                    if (isBlockFilter) {
                        int count = filterCount(stringSetting.getValue());
                        String label = count == 0 ? "All ores - click to choose"
                                : count + " block type" + (count == 1 ? "" : "s") + " selected";
                        Render2D.text(g, label, x + 18, controlY + 5,
                                count == 0 ? 0xFF747A90 : 0xFFD6D9E6, false);
                        Render2D.text(g, ">", x + width - 24, controlY + 5, 0xFF8D93A9, false);
                    } else {
                        String value = stringSetting.getValue();
                        String label = value.isEmpty() ? "Click to type..." : fitText(value, controlWidth - 14);
                        Render2D.text(g, label, x + 18, controlY + 5,
                                editing ? 0xFFFFFFFF : value.isEmpty() ? 0xFF747A90 : 0xFFD6D9E6, false);
                    }
                    widgetBounds.put(setting, new Rect(x + 12, controlY, controlWidth, 22));
                }
                if (!setting.getDescription().isEmpty() && mouseY >= controlY && mouseY <= controlY + 22
                        && mouseX >= x + 12 && mouseX <= x + 12 + controlWidth) {
                    tooltip = setting.getDescription();
                }
            }
            rowY += rowHeight;
        }
        g.disableScissor();

        if (tooltip != null) {
            Render2D.tooltip(g, tooltip, mouseX, mouseY + 18);
        }

        if (maxScroll > 0) {
            int trackX = x + width - 6;
            int trackHeight = listBottom - listTop;
            int thumb = Math.max(18, trackHeight * trackHeight / Math.max(1, contentHeight));
            int thumbY = listTop + (int) ((trackHeight - thumb) * (settingsScroll / (float) maxScroll));
            g.fill(trackX, listTop, trackX + 2, listBottom, 0xFF2E3141);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumb, theme);
        }

        if (keybindWarningTimer > 0 && !keybindWarning.isEmpty()) {
            int warnY = y + height - 28;
            Render2D.roundRect(g, x + 12, warnY, width - 24, 20, 5, 0xCC4A1F2B);
            Render2D.centeredText(g, keybindWarning, x + 12 + (width - 24) / 2.0F, warnY + 4,
                    0xFFFFD9DE, false);
        }
    }

    private void drawKeybindRow(GuiGraphics g, Module module, int x, int rowY, int width, int theme) {
        Render2D.text(g, "Keybind", x + 12, rowY, 0xFFC7CBDA, false);
        int controlY = rowY + 14;
        int controlWidth = width - 24;
        boolean listening = keybindModule == module;
        Render2D.roundRect(g, x + 12, controlY, controlWidth, 22, 6, listening ? theme : 0xFF232634);
        String label = listening ? "Press a key..." : keyLabel(module.getKeybind());
        Render2D.centeredText(g, label, x + 12 + controlWidth / 2.0F, controlY + 5,
                listening ? 0xFFFFFFFF : 0xFFD6D9E6, false);
        widgetBounds.put(new KeybindRef(module), new Rect(x + 12, controlY, controlWidth, 22));
    }

    private static String keyLabel(int key) {
        if (key < 0 || key == GLFW.GLFW_KEY_UNKNOWN) return "None";
        String name = Mc.keyName(key);
        return name.isEmpty() ? "Key " + key : name;
    }

    private static boolean isBlockFilterSetting(StringSetting setting) {
        return setting != null && "Block Filter".equalsIgnoreCase(setting.getName());
    }

    private static int filterCount(String value) {
        if (value == null || value.isBlank()) return 0;
        int count = 0;
        for (String part : value.split(",")) if (!part.isBlank()) count++;
        return count;
    }

    private void drawToggle(GuiGraphics g, int x, int y, boolean on, int theme) {
        Render2D.roundRect(g, x, y, 30, 16, 8, on ? theme : 0xFF3A3D4D);
        Render2D.roundRect(g, on ? x + 16 : x + 2, y + 2, 12, 12, 6, 0xFFF5F5FA);
    }

    /* ------------------------------------------------------------------ */
    /* Ore block picker                                                    */
    /* ------------------------------------------------------------------ */

    private void openBlockPicker(StringSetting setting) {
        blockPickerSetting = setting;
        blockPickerOpen = true;
        blockPickerQuery = "";
        blockPickerScroll = 0;
        keybindListening = null;
        keybindModule = null;
        textEditing = null;
        colorPicker = null;
        keybindsOpen = false;
        globalKeybindEditing = -1;
        if (blockPickerEntries.isEmpty()) {
            for (Object id : Mc.blockIds()) {
                String path = Mc.blockIdPath(id);
                if (path.contains("ore") || path.equals("ancient_debris")) {
                    blockPickerEntries.add(id.toString());
                }
            }
            blockPickerEntries.sort(String.CASE_INSENSITIVE_ORDER);
        }
        blockPickerSelected.clear();
        String value = setting.getValue();
        if (value != null && !value.isBlank()) {
            for (String token : value.split(",")) {
                String wanted = token.trim();
                if (wanted.isEmpty()) continue;
                for (String entry : blockPickerEntries) {
                    if (entry.equalsIgnoreCase(wanted) || blockPath(entry).equalsIgnoreCase(wanted)) {
                        blockPickerSelected.add(entry);
                        break;
                    }
                }
            }
        }
    }

    private void closeBlockPicker() {
        blockPickerOpen = false;
        blockPickerSetting = null;
        blockPickerQuery = "";
        blockPickerScroll = 0;
    }

    private void applyBlockPicker() {
        if (blockPickerSetting != null) {
            blockPickerSetting.setValue(String.join(",", blockPickerSelected));
            if (PhantomClient.config() != null) PhantomClient.config().saveSoon();
        }
        closeBlockPicker();
    }

    private List<String> filteredBlockPicker() {
        String query = blockPickerQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return blockPickerEntries;
        List<String> matches = new ArrayList<>();
        for (String entry : blockPickerEntries) {
            if (entry.toLowerCase(Locale.ROOT).contains(query)) matches.add(entry);
        }
        return matches;
    }

    private static String blockPath(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    private static String blockDisplayName(String id) {
        String path = blockPath(id);
        StringBuilder out = new StringBuilder(path.length());
        boolean upper = true;
        for (char c : path.toCharArray()) {
            if (c == '_') {
                out.append(' ');
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        int colon = id.indexOf(':');
        if (colon > 0 && !"minecraft".equals(id.substring(0, colon))) {
            out.append(" (").append(id, 0, colon).append(')');
        }
        return out.toString();
    }

    private void drawBlockPicker(GuiGraphics g, int theme, int mouseX, int mouseY) {
        g.fill(0, 0, width, height, 0x88000000);
        int pw = 440;
        int ph = 376;
        int ox = Math.max(6, Math.min(width - pw - 6, panelX + 28));
        int oy = Math.max(6, Math.min(height - ph - 6, panelY + 28));
        blockPickerPanel = new Rect(ox, oy, pw, ph);
        Render2D.roundRect(g, ox + 5, oy + 6, pw, ph, 12, 0x88000000);
        Render2D.roundRect(g, ox, oy, pw, ph, 12, 0xFF151720);
        Render2D.roundOutline(g, ox, oy, pw, ph, 12, 1, Render2D.withAlpha(theme, 180));

        Render2D.text(g, "SELECT ORE BLOCKS", ox + 14, oy + 12, theme, true);
        Render2D.text(g, "Click a block to include or exclude it", ox + 14, oy + 26, 0xFF747A90, false);
        blockPickerClose = new Rect(ox + pw - 30, oy + 9, 20, 20);
        Render2D.roundRect(g, blockPickerClose.x(), blockPickerClose.y(), 18, 18, 6, 0xFF8B2D3A);
        Render2D.text(g, "x", blockPickerClose.x() + 6, blockPickerClose.y() + 1, 0xFFFFFFFF, false);

        blockPickerSearch = new Rect(ox + 14, oy + 44, pw - 28, 24);
        Render2D.roundRect(g, blockPickerSearch.x(), blockPickerSearch.y(), blockPickerSearch.width(),
                blockPickerSearch.height(), 6, 0xFF222531);
        Render2D.roundOutline(g, blockPickerSearch.x(), blockPickerSearch.y(), blockPickerSearch.width(),
                blockPickerSearch.height(), 6, 1, Render2D.withAlpha(theme, 150));
        String query = blockPickerQuery.isEmpty() ? "Search blocks..." : blockPickerQuery;
        Render2D.text(g, query, blockPickerSearch.x() + 8, blockPickerSearch.y() + 6,
                blockPickerQuery.isEmpty() ? 0xFF6C7186 : 0xFFE7E9F3, false);
        if ((frameCount / 20) % 2 == 0) {
            int caret = blockPickerSearch.x() + 8 + Render2D.textWidth(query);
            g.fill(caret, blockPickerSearch.y() + 6, caret + 1, blockPickerSearch.y() + 18, theme);
        }

        List<String> entries = filteredBlockPicker();
        int rowH = 18;
        blockPickerList = new Rect(ox + 14, oy + 76, pw - 28, ph - 148);
        Render2D.roundRect(g, blockPickerList.x(), blockPickerList.y(), blockPickerList.width(),
                blockPickerList.height(), 7, 0xFF1B1D28);
        int maxScroll = Math.max(0, entries.size() * rowH - blockPickerList.height() + 6);
        blockPickerScroll = Math.max(0, Math.min(blockPickerScroll, maxScroll));
        g.enableScissor(blockPickerList.x() + 1, blockPickerList.y() + 1,
                blockPickerList.x() + blockPickerList.width() - 1,
                blockPickerList.y() + blockPickerList.height() - 1);
        int rowY = blockPickerList.y() + 3 - blockPickerScroll;
        for (String entry : entries) {
            if (rowY + rowH >= blockPickerList.y() && rowY <= blockPickerList.y() + blockPickerList.height()) {
                boolean selected = blockPickerSelected.contains(entry);
                boolean hover = Render2D.contains(blockPickerList.x() + 3, rowY, mouseX, mouseY,
                        blockPickerList.width() - 8, rowH);
                if (selected || hover) {
                    Render2D.roundRect(g, blockPickerList.x() + 3, rowY, blockPickerList.width() - 8, rowH - 1, 4,
                            selected ? Render2D.withAlpha(theme, 95) : 0xFF242735);
                }
                int boxX = blockPickerList.x() + 7;
                int boxY = rowY + 2;
                Render2D.roundRect(g, boxX, boxY, 13, 13, 3, selected ? theme : 0xFF2A2D3B);
                Render2D.roundOutline(g, boxX, boxY, 13, 13, 3, 1, selected ? theme : 0xFF454A5E);
                if (selected) Render2D.text(g, "x", boxX + 4, boxY + 1, 0xFF10121A, false);
                Render2D.text(g, blockDisplayName(entry), blockPickerList.x() + 27, rowY + 3,
                        selected ? 0xFFFFFFFF : 0xFFB9BED0, false);
            }
            rowY += rowH;
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int trackX = blockPickerList.x() + blockPickerList.width() - 5;
            int trackHeight = blockPickerList.height();
            int thumb = Math.max(18, trackHeight * trackHeight / Math.max(1, entries.size() * rowH));
            int thumbY = blockPickerList.y() + (int) ((trackHeight - thumb) * (blockPickerScroll / (float) maxScroll));
            g.fill(trackX, blockPickerList.y(), trackX + 2, blockPickerList.y() + trackHeight, 0xFF2E3141);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumb, theme);
        }

        int buttonY = oy + ph - 52;
        blockPickerDone = new Rect(ox + 14, buttonY, 100, 26);
        blockPickerAll = new Rect(ox + 124, buttonY, 100, 26);
        blockPickerCancel = new Rect(ox + 234, buttonY, 100, 26);
        drawPickerButton(g, blockPickerDone, "Done", "done", theme, mouseX, mouseY);
        drawPickerButton(g, blockPickerAll, "Show All", "all", theme, mouseX, mouseY);
        drawPickerButton(g, blockPickerCancel, "Cancel", "cancel", theme, mouseX, mouseY);

        String status = blockPickerSelected.isEmpty()
                ? "Nothing selected - all detected ores will be shown"
                : blockPickerSelected.size() + " block type" + (blockPickerSelected.size() == 1 ? "" : "s") + " selected";
        Render2D.text(g, truncate(status, pw - 28), ox + 14, oy + ph - 20, 0xFF6F748A, false);
    }

    private void drawPickerButton(GuiGraphics g, Rect rect, String label, String id, int theme, int mouseX, int mouseY) {
        boolean hover = rect.contains(mouseX, mouseY);
        boolean primary = "done".equals(id);
        Render2D.roundRect(g, rect.x(), rect.y(), rect.width(), rect.height(), 6,
                primary ? Render2D.withAlpha(theme, hover ? 230 : 190)
                        : hover ? 0xFF303446 : 0xFF252835);
        Render2D.centeredText(g, label, rect.x() + rect.width() / 2.0F, rect.y() + 7, 0xFFF0F1F7, false);
    }

    private boolean handleBlockPickerClick(int mx, int my) {
        if (blockPickerClose != null && blockPickerClose.contains(mx, my)) {
            closeBlockPicker();
            return true;
        }
        if (blockPickerDone != null && blockPickerDone.contains(mx, my)) {
            applyBlockPicker();
            return true;
        }
        if (blockPickerAll != null && blockPickerAll.contains(mx, my)) {
            blockPickerSelected.clear();
            return true;
        }
        if (blockPickerCancel != null && blockPickerCancel.contains(mx, my)) {
            closeBlockPicker();
            return true;
        }
        if (blockPickerSearch != null && blockPickerSearch.contains(mx, my)) {
            return true;
        }
        if (blockPickerList != null && blockPickerList.contains(mx, my)) {
            int index = (my - blockPickerList.y() - 3 + blockPickerScroll) / 18;
            List<String> entries = filteredBlockPicker();
            if (index >= 0 && index < entries.size()) {
                String entry = entries.get(index);
                if (!blockPickerSelected.remove(entry)) blockPickerSelected.add(entry);
            }
            return true;
        }
        return true;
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
        keybindsOpen = false;
        globalKeybindEditing = -1;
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

    /* ------------------------------------------------------------------ */
    /* Global keybind overlay                                              */
    /* ------------------------------------------------------------------ */

    private void openKeybinds() {
        keybindsOpen = true;
        profilesOpen = false;
        blockPickerOpen = false;
        keybindListening = null;
        keybindModule = null;
        textEditing = null;
        colorPicker = null;
        globalKeybindEditing = -1;
    }

    private void closeKeybinds() {
        keybindsOpen = false;
        globalKeybindEditing = -1;
    }

    private int globalKey(int index) {
        ConfigManager config = PhantomClient.config();
        if (config == null) return -1;
        return switch (index) {
            case 0 -> config.getClickGuiKey();
            case 1 -> config.getHudEditorKey();
            case 2 -> config.getPanicKey();
            default -> -1;
        };
    }

    private void applyGlobalKey(int index, int key) {
        ConfigManager config = PhantomClient.config();
        if (config == null) return;
        switch (index) {
            case 0 -> config.setClickGuiKey(key);
            case 1 -> config.setHudEditorKey(key);
            case 2 -> config.setPanicKey(key);
            default -> { }
        }
    }

    private static String globalKeyLabel(int index) {
        return switch (index) {
            case 0 -> "Click GUI";
            case 1 -> "HUD Editor";
            case 2 -> "Panic (disable all)";
            default -> "Unknown";
        };
    }

    private void drawKeybindsOverlay(GuiGraphics g, int theme, int mouseX, int mouseY) {
        keybindTargets.clear();
        int pw = 360;
        int ph = 232;
        int ox = Math.max(6, Math.min(width - pw - 6, panelX + 54));
        int oy = Math.max(6, Math.min(height - ph - 6, panelY + 54));
        g.fill(0, 0, width, height, 0x77000000);
        Render2D.roundRect(g, ox + 5, oy + 6, pw, ph, 12, 0x88000000);
        Render2D.roundRect(g, ox, oy, pw, ph, 12, 0xFF151720);
        Render2D.roundOutline(g, ox, oy, pw, ph, 12, 1, Render2D.withAlpha(theme, 170));
        Render2D.text(g, "KEYBINDS", ox + 14, oy + 12, theme, true);
        Render2D.roundRect(g, ox + pw - 28, oy + 9, 18, 18, 6, 0xFF8B2D3A);
        Render2D.text(g, "x", ox + pw - 22, oy + 10, 0xFFFFFFFF, false);
        keybindTargets.add(new OverlayTarget("close", -1, new Rect(ox + pw - 30, oy + 7, 22, 22)));

        for (int i = 0; i < 3; i++) {
            int rowY = oy + 44 + i * 42;
            Render2D.text(g, globalKeyLabel(i), ox + 14, rowY + 7, 0xFFC7CBDA, false);
            Rect pill = new Rect(ox + pw - 150, rowY, 136, 24);
            boolean editing = globalKeybindEditing == i;
            Render2D.roundRect(g, pill.x(), pill.y(), pill.width(), pill.height(), 6,
                    editing ? theme : 0xFF232634);
            String label = editing ? "Press a key..." : keyLabel(globalKey(i));
            Render2D.centeredText(g, label, pill.x() + pill.width() / 2.0F, pill.y() + 7,
                    editing ? 0xFFFFFFFF : 0xFFD6D9E6, false);
            keybindTargets.add(new OverlayTarget("bind", i, pill));
            if (i < 2) g.fill(ox + 14, rowY + 32, ox + pw - 14, rowY + 33, 0xFF232634);
        }

        Render2D.text(g, "Click a key, then press a new key. Backspace unbinds.",
                ox + 14, oy + ph - 24, 0xFF6F748A, false);
    }

    private boolean handleKeybindsClick(int mx, int my) {
        for (int i = keybindTargets.size() - 1; i >= 0; i--) {
            OverlayTarget target = keybindTargets.get(i);
            if (!target.rect().contains(mx, my)) continue;
            if ("close".equals(target.action())) {
                closeKeybinds();
            } else if ("bind".equals(target.action())) {
                globalKeybindEditing = target.index();
            }
            return true;
        }
        return true;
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
    protected Boolean phantomClick(double mouseX, double mouseY, int button) {
        if (button != 0) return null;
        // A click elsewhere finishes text editing; string rows re-arm it below.
        textEditing = null;
        int mx = (int) mouseX;
        int my = (int) mouseY;
        int w = PANEL_WIDTH;
        int h = PANEL_HEIGHT;
        if (blockPickerOpen) {
            return handleBlockPickerClick(mx, my);
        }
        if (keybindsOpen) {
            return handleKeybindsClick(mx, my);
        }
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
        if (keybindsButton != null && keybindsButton.contains(mx, my)) {
            openKeybinds();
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
                scrollTarget = 0;
                settingsScroll = 0;
                settingsScrollTarget = 0;
                keybindListening = null;
                keybindModule = null;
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
            int index = (my - listY + Math.round(scroll)) / ROW_HEIGHT;
            if (index >= 0 && index < modules.size()) {
                Module module = modules.get(index);
                int rowRight = listX + listWidth - 10;
                if (mx >= rowRight - 12) {
                    boolean same = expandedModule != null && expandedModule.equals(module.getName());
                    expandedModule = same ? null : module.getName();
                    settingsScroll = 0;
                    settingsScrollTarget = 0;
                    keybindListening = null;
                    keybindModule = null;
                    textEditing = null;
                    colorPicker = null;
                } else {
                    module.toggle();
                }
                return true;
            }
        }

        if (expandedModule != null && handleSettingClick(mx, my)) return true;
        return null;
    }

    private boolean handleSettingClick(int mx, int my) {
        Module module = PhantomClient.MODULES.getModule(expandedModule);
        if (module == null) return false;
        Rect toggle = widgetBounds.get(new ToggleRef(module));
        if (toggle != null && toggle.contains(mx, my)) { module.toggle(); return true; }
        Rect keybind = widgetBounds.get(new KeybindRef(module));
        if (keybind != null && keybind.contains(mx, my)) {
            keybindModule = module;
            keybindListening = null;
            textEditing = null;
            return true;
        }
        Rect reset = widgetBounds.get(new ResetRef(module));
        if (reset != null && reset.contains(mx, my)) {
            module.resetToDefaults();
            if (PhantomClient.config() != null) PhantomClient.config().saveSoon();
            return true;
        }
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
                keybindModule = null;
            } else if (setting instanceof StringSetting stringSetting) {
                if (isBlockFilterSetting(stringSetting)) {
                    openBlockPicker(stringSetting);
                } else {
                    textEditing = stringSetting;
                }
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
    protected Boolean phantomDrag(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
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
            float newHue = (float) Math.max(0.0, Math.min(1.0, (mouseX - (panelX + PANEL_WIDTH - 238)) / 200.0F));
            int rgb = Color.HSBtoRGB(newHue, 1.0F, 1.0F) & 0xFFFFFF;
            colorPicker.setComponents(colorPicker.alpha(), (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
            return true;
        }
        return null;
    }

    @Override
    protected Boolean phantomRelease(double mouseX, double mouseY, int button) {
        draggingPanel = false;
        draggedSlider = null;
        draggingColor = false;
        return null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double amount) {
        if (blockPickerOpen) {
            if (blockPickerList != null && blockPickerList.contains((int) mouseX, (int) mouseY)) {
                List<String> entries = filteredBlockPicker();
                int maxScroll = Math.max(0, entries.size() * 18 - blockPickerList.height() + 6);
                blockPickerScroll = Math.max(0, Math.min(blockPickerScroll - (int) (amount * 18), maxScroll));
            }
            return true;
        }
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
        // Settings panel: scroll the expanded module's setting list.
        if (expandedModule != null) {
            int settingsX = settingsLeft();
            int settingsY = panelY + HEADER_HEIGHT + 10;
            int settingsH = PANEL_HEIGHT - HEADER_HEIGHT - 20;
            if (mouseX >= settingsX && mouseX <= settingsX + SETTINGS_WIDTH
                    && mouseY >= settingsY + 72 && mouseY <= settingsY + settingsH - 8) {
                settingsScrollTarget -= (float) (amount * 20.0);
                return true;
            }
        }
        int listX = panelX + NAV_WIDTH + 12;
        int listY = panelY + HEADER_HEIGHT + 44;
        int listWidth = PANEL_WIDTH - NAV_WIDTH - (expandedModule == null ? 24 : SETTINGS_WIDTH + 36);
        if (mouseX >= listX && mouseX <= listX + listWidth && mouseY >= listY - 6
                && mouseY <= listY + PANEL_HEIGHT - HEADER_HEIGHT - 66) {
            scrollTarget -= (float) (amount * 22.0);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, amount);
    }

    @Override
    protected Boolean phantomKey(int keyCode, int scanCode, int modifiers) {
        if (blockPickerOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closeBlockPicker();
            } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                applyBlockPicker();
            } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !blockPickerQuery.isEmpty()) {
                blockPickerQuery = blockPickerQuery.substring(0, blockPickerQuery.length() - 1);
                blockPickerScroll = 0;
            }
            return true;
        }
        if (keybindsOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (globalKeybindEditing >= 0) {
                    globalKeybindEditing = -1;
                } else {
                    closeKeybinds();
                }
            } else if (globalKeybindEditing >= 0) {
                int key = keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE ? -1 : keyCode;
                applyGlobalKey(globalKeybindEditing, key);
                globalKeybindEditing = -1;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (textEditing != null) { textEditing = null; return true; }
            if (profilesOpen) { profilesOpen = false; return true; }
            if (keybindListening != null) { keybindListening = null; return true; }
            if (keybindModule != null) { keybindModule = null; return true; }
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
        if (keybindModule != null) {
            Module module = keybindModule;
            int key = keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE ? -1 : keyCode;
            module.setKeybind(key);
            keybindModule = null;
            if (key >= 0) {
                Module conflict = PhantomClient.MODULES.findKeyConflict(key, module);
                if (PhantomClient.MODULES.isReservedKey(key)) {
                    keybindWarning = "Reserved: GUI key";
                    keybindWarningTimer = 2.0F;
                } else if (conflict != null) {
                    keybindWarning = "Conflict: " + conflict.getName();
                    keybindWarningTimer = 2.0F;
                }
            }
            if (PhantomClient.config() != null) PhantomClient.config().saveSoon();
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
            scrollTarget = 0;
            return true;
        }
        return null;
    }

    @Override
    protected Boolean phantomChar(char character, int modifiers) {
        if (blockPickerOpen) {
            if (character >= ' ' && character != 127 && blockPickerQuery.length() < 48) {
                blockPickerQuery += character;
                blockPickerScroll = 0;
            }
            return true;
        }
        if (keybindsOpen) return true;
        if (profilesOpen) {
            if (character >= ' ' && character != 127 && profileName.length() < 32) profileName += character;
            return true;
        }
        if (searchFocused && character >= ' ' && character != 127) {
            if (search.length() < 48) {
                search += character;
                scroll = 0;
                scrollTarget = 0;
            }
            return true;
        }
        if (textEditing != null) {
            if (character >= ' ' && character != 127) {
                textEditing.setValue(textEditing.getValue() + character);
            }
            return true;
        }
        return null;
    }

    @Override
    public void onClose() {
        // Panel position and overlay state are persisted by config.save() →
        // buildProfileJson(); a throwaway saveState() here does nothing.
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

    /** The per-module keybind ("macro") row in the settings panel. */
    private record KeybindRef(Module module) {}
    private record ResetRef(Module module) {}
}
