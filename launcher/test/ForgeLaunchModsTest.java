package phantom.launcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ForgeLaunchModsTest {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom forge test ");
        try {
            Path jar = root.resolve("external Phantom.jar");
            try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
                for (String entry : List.of("META-INF/mods.toml", "com/phantom/client/ForgeClient.class")) {
                    zip.putNextEntry(new ZipEntry(entry));
                    zip.closeEntry();
                }
            }
            var forge = new MinecraftInstall.ResolvedVersion("test", "1.21.1", Map.of(),
                    "net.minecraftforge.bootstrap.ForgeBootstrap", null, null, null);
            var vanilla = new MinecraftInstall.ResolvedVersion("test", "1.21.1", Map.of(),
                    "net.minecraft.client.main.Main", null, null, null);
            expect(List.of(jar), ForgeLaunchMods.prepare(root, forge, jar.toString(), true, ignored -> {}));
            expect(List.of(), ForgeLaunchMods.prepare(root, vanilla, jar.toString(), true, ignored -> {}));
            Path mods = root.resolve("mods");
            if (Files.exists(mods)) throw new AssertionError("mods folder was created");
            Files.createDirectory(mods);
            Path existing = Files.copy(jar, mods.resolve("installed.jar"));
            expect(List.of(), ForgeLaunchMods.prepare(root, forge, jar.toString(), true, ignored -> {}));
            Files.move(existing, mods.resolve("installed.jar.disabled"));
            expect(List.of(), ForgeLaunchMods.prepare(root, forge, jar.toString(), true, ignored -> {}));
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void expect(List<Path> expected, List<Path> actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
