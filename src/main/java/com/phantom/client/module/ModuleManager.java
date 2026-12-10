package com.phantom.client.module;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.event.events.TickEvent;
import com.phantom.client.module.modules.combat.*;
import com.phantom.client.module.modules.misc.*;
import com.phantom.client.module.modules.movement.*;
import com.phantom.client.module.modules.player.*;
import com.phantom.client.module.modules.render.*;
import com.phantom.client.module.modules.world.*;

import java.util.*;
import java.util.stream.Collectors;

/** Central registry for all Phantom modules. */
public final class ModuleManager {
    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final Map<Category, List<Module>> byCategory = new EnumMap<>(Category.class);

    /** Class-style names used by older configs and external tooling. */
    private static final Map<String, String> CLASS_ALIASES = Map.of(
            normalize("ClickGuiModule"), "Click GUI",
            normalize("HudEditorModule"), "HUD Editor",
            normalize("TimerModule"), "Timer"
    );

    public ModuleManager() {
        for (Category category : Category.values()) byCategory.put(category, new ArrayList<>());
    }

    public void registerModules() {
        // Combat
        register(new KillAura());
        register(new AimAssist());
        register(new AutoClicker());
        register(new ReachDisplay());
        register(new Criticals());
        register(new Velocity());
        register(new AntiKnockback());
        register(new TriggerBot());
        register(new Hitbox());
        register(new AutoTotem());
        register(new AutoArmor());
        register(new CrystalAura());
        register(new Surround());
        register(new AutoGapple());
        register(new ShieldBreaker());
        register(new TargetHud());
        register(new ComboCounter());
        // Movement
        register(new Sprint());
        register(new AutoSprint());
        register(new Speed());
        register(new Step());
        register(new SafeWalk());
        register(new Jesus());
        register(new NoSlow());
        register(new Flight());
        register(new LongJump());
        register(new Spider());
        register(new InventoryMove());
        register(new KeepSprint());
        register(new Blink());
        register(new TimerModule());
        // Player
        register(new FullBright());
        register(new NoFall());
        register(new FastPlace());
        register(new FastBreak());
        register(new AutoTool());
        register(new AutoEat());
        register(new AntiAFK());
        register(new AutoFish());
        register(new ChestStealer());
        register(new InventoryCleaner());
        register(new InventorySorter());
        register(new ItemScroller());
        register(new Freecam());
        register(new NameProtect());
        // Render
        register(new Esp());
        register(new PlayerEsp());
        register(new MobEsp());
        register(new ItemEsp());
        register(new ChestEsp());
        register(new Tracers());
        register(new Nametags());
        register(new StorageEsp());
        register(new Chams());
        register(new Breadcrumbs());
        register(new SinglePlayerWaypoints());
        register(new BlockOverlay());
        register(new ChinaHat());
        register(new ArrayListModule());
        // World
        register(new XRay());
        register(new SeedFinder());
        register(new Nuker());
        register(new Scaffold());
        register(new Eagle());
        register(new FastMine());
        register(new AutoBuild());
        register(new CaveFinder());
        register(new OreEsp());
        register(new AntiFire());
        register(new WeatherChanger());
        // Misc / HUD
        register(new DiscordRpc());
        register(new HudEditorModule());
        register(new ClickGuiModule());
        register(new NotificationsModule());
        register(new AntiCrash());
        register(new CompatibilityChecks());
        register(new CrashLogs());
        register(new UpdateNotices());
        register(new EnabledFeatures());
        register(new PacketLogger());
        register(new PacketDelay());
        register(new PacketDrop());
        // Accessibility
        register(new Subtitles());
        register(new ReducedFlashing());
        register(new CameraMotion());
        register(new HighContrast());
        register(new ClientSounds());
        register(new ModuleList());
        register(new Coordinates());
        register(new FpsCounter());
        register(new PingDisplay());
        register(new Keystrokes());
        register(new CpsCounter());
        register(new ArmorHud());
        register(new PotionHud());
        register(new SessionInfo());

        // Modules that can desync the client from the server are disabled on logout/panic.
        for (String name : new String[]{"Flight", "Blink", "Timer", "LongJump", "Spider",
                "Jesus", "Speed", "Step", "Nuker", "Freecam"}) {
            Module module = getModule(name);
            if (module != null) module.setUnsafe(true);
        }
        PhantomClient.LOGGER.info("Registered {} Phantom modules", modules.size());
    }

    private void register(Module module) {
        String key = normalize(module.getName());
        if (modules.containsKey(key)) {
            PhantomClient.LOGGER.warn("Duplicate module name: {}", module.getName());
            return;
        }
        modules.put(key, module);
        byCategory.get(module.getCategory()).add(module);
    }

    public static String normalize(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replace(" ", "_").replace("-", "_");
    }

    public Module getModule(String name) {
        String key = normalize(name);
        Module module = modules.get(key);
        if (module != null) return module;
        String alias = CLASS_ALIASES.get(key);
        return alias == null ? null : modules.get(normalize(alias));
    }

    public <T extends Module> T getModule(Class<T> type) {
        for (Module module : modules.values()) if (type.isInstance(module)) return type.cast(module);
        return null;
    }

    public List<Module> getModules() { return new ArrayList<>(modules.values()); }
    public List<Module> getModules(Category category) { return new ArrayList<>(byCategory.get(category)); }

    public List<Module> getEnabledModules() {
        return modules.values().stream().filter(Module::isEnabled).collect(Collectors.toList());
    }

    public List<Module> getVisibleModules() {
        return modules.values().stream().filter(m -> m.isEnabled() && m.isDrawn() && m.isVisible()).collect(Collectors.toList());
    }

    public Module getTarget(String name) {
        for (Module module : modules.values()) if (module.getName().equalsIgnoreCase(name)) return module;
        return getModule(name);
    }

    public void onKey(int key) {
        // GLFW_KEY_UNKNOWN is -1 and 0 is never a real key; both mean "no bind".
        if (key <= 0) return;
        for (Module module : modules.values()) {
            if (module.getKeybind() == key) module.toggle();
        }
    }

    /** First module other than {@code requester} bound to {@code key}, or null. */
    public Module findKeyConflict(int key, Module requester) {
        if (key < 0 || requester == null) return null;
        for (Module module : modules.values()) {
            if (module != requester && module.getKeybind() == key) return module;
        }
        return null;
    }

    /** True for the GUI, HUD editor and panic keys. */
    public boolean isReservedKey(int key) {
        return key == PhantomClient.clickGuiKey || key == PhantomClient.hudEditorKey || key == PhantomClient.panicKey;
    }

    public void onTick(TickEvent event) {
        for (Module module : modules.values()) {
            if (!module.isEnabled()) continue;
            try { module.onTick(); }
            catch (Exception e) { PhantomClient.LOGGER.error("Error ticking {}", module.getName(), e); }
        }
    }

    public void onRender2D(Render2DEvent event) {
        for (Module module : modules.values()) {
            if (module.isEnabled()) {
                try { module.onRender2D(event); }
                catch (Exception e) { PhantomClient.LOGGER.error("Error rendering {}", module.getName(), e); }
            }
        }
    }

    public void onRender3D(Render3DEvent event, float partialTick) {
        for (Module module : modules.values()) {
            if (module.isEnabled()) {
                try { module.onRender3D(event, partialTick); }
                catch (Exception e) { PhantomClient.LOGGER.error("Error rendering world for {}", module.getName(), e); }
            }
        }
    }

    public void onFrame(float delta) {
        for (Module module : modules.values()) {
            if (module.isEnabled()) {
                try { module.onFrame(delta); }
                catch (Exception e) { PhantomClient.LOGGER.error("Error in frame callback for {}", module.getName(), e); }
            }
        }
    }

    public void disableAll() {
        for (Module module : modules.values()) module.setEnabled(false);
    }

    /** Safety layer: drop modules flagged as unsafe (e.g. on logout). */
    public void disableUnsafe() {
        for (Module module : modules.values()) {
            if (module.isUnsafe()) module.setEnabled(false);
        }
    }

    public int enabledCount() { return (int) modules.values().stream().filter(Module::isEnabled).count(); }
}
