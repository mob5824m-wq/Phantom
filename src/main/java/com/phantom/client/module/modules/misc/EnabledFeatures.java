package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

import java.util.ArrayList;
import java.util.List;

/**
 * Safety/convenience: print (and log) a readable list of currently enabled Phantom features,
 * grouped by category, plus per-loader/profile context - useful for bug reports and for
 * checking which diagnostic tools (packet logging/delay/drop, crash logs...) are active.
 * One-shot; prints then disables itself.
 */
public final class EnabledFeatures extends Module {
    public EnabledFeatures() { super("EnabledFeatures", "List currently enabled modules.", Category.MISC); }

    @Override
    protected void onEnable() {
        List<String> lines = report();
        for (String line : lines) {
            PhantomClient.LOGGER.info(line);
            if (Mc.inGame()) Mc.message(line);
        }
        setEnabled(false);   // one-shot
    }

    /** Multi-line report; one header per category plus indented module names. */
    public List<String> report() {
        List<String> lines = new ArrayList<>();
        int total = PhantomClient.MODULES == null ? 0 : PhantomClient.MODULES.getModules().size();
        int enabledCount = PhantomClient.MODULES == null ? 0 : PhantomClient.MODULES.enabledCount();
        lines.add("EnabledFeatures: " + enabledCount + " / " + total + " modules enabled");

        for (Category category : Category.values()) {
            List<Module> modules = PhantomClient.MODULES == null
                    ? List.of() : PhantomClient.MODULES.getModules(category);
            List<String> on = new ArrayList<>();
            for (Module module : modules) if (module.isEnabled()) on.add(module.getName());
            if (on.isEmpty()) continue;
            lines.add(category.displayName() + " (" + on.size() + "):");
            for (String name : on) lines.add("  - " + name);
        }
        if (lines.size() == 1) lines.add("  (no modules enabled)");
        return lines;
    }
}
