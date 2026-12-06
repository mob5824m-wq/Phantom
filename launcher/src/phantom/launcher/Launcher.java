package phantom.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Starts Minecraft and forwards its output to the console panel. */
public final class Launcher {
    /** The game process is started on the launch worker and polled from the EDT. */
    private volatile Process process;

    /** Starts the game and returns immediately; output pumps run on daemon threads. */
    public Process start(MinecraftInstall.Preparation preparation, Consumer<String> stdout,
                         Consumer<String> stderr, Consumer<String> system) throws IOException {
        if (isRunning()) {
            throw new IOException("Minecraft is already running.");
        }
        if (system != null) {
            system.accept("Launch command: " + preparation.redactedCommand);
        }
        ProcessBuilder builder = new ProcessBuilder(preparation.command);
        builder.directory(preparation.workingDirectory.toFile());
        builder.redirectErrorStream(false);
        Process started = builder.start();
        this.process = started;
        pump(started.getInputStream(), stdout, "stdout");
        pump(started.getErrorStream(), stderr, "stderr");
        return started;
    }

    public boolean isRunning() {
        return process != null && process.isAlive();
    }

    public Process process() {
        return process;
    }

    public int waitFor() throws InterruptedException {
        if (process == null) {
            throw new IllegalStateException("No game process has been started");
        }
        return process.waitFor();
    }

    /** Requests a clean stop, escalating to a forced stop if the game does not exit. */
    public void stop(Consumer<String> system) {
        Process current = process;
        if (current == null || !current.isAlive()) {
            return;
        }
        if (system != null) {
            system.accept("Stopping Minecraft process " + current.pid() + "...");
        }
        current.destroy();
        Thread killer = new Thread(() -> {
            try {
                if (!current.waitFor(5, TimeUnit.SECONDS)) {
                    current.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                current.destroyForcibly();
            }
        }, "phantom-stop");
        killer.setDaemon(true);
        killer.start();
    }

    private void pump(InputStream stream, Consumer<String> consumer, String name) {
        if (stream == null || consumer == null) {
            return;
        }
        Thread thread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    consumer.accept(line);
                }
            } catch (IOException e) {
                consumer.accept("[" + name + "] stream closed: " + e.getMessage());
            }
        }, "phantom-" + name);
        thread.setDaemon(true);
        thread.start();
    }
}
