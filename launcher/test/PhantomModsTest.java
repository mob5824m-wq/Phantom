package phantom.launcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Offline test for the launcher's "Enable Phantom hacks" master switch. */
public class PhantomModsTest {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom toggle test ");
        try {
            if (PhantomMods.setEnabled(root, false, ignored -> { })) {
                throw new AssertionError("switching an instance without mods/ should do nothing");
            }
            Path mods = Files.createDirectory(root.resolve("mods"));
            Path client = mods.resolve("phantom-1.0.0.jar");
            Path userDisabled = mods.resolve("phantom-old.jar.disabled");
            Path unrelated = mods.resolve("sodium.jar");
            writeJar(client, true);
            writeJar(userDisabled, true);
            writeJar(unrelated, false);

            if (!PhantomMods.setEnabled(root, false, ignored -> { })) {
                throw new AssertionError("expected the Phantom jar to be parked");
            }
            Path parked = mods.resolve("phantom-1.0.0.jar.phantom-off");
            if (!Files.isRegularFile(parked)) throw new AssertionError("Phantom jar was not parked");
            if (Files.exists(client)) throw new AssertionError("Phantom jar is still enabled");
            if (!Files.isRegularFile(userDisabled)) throw new AssertionError("user-disabled jar was moved");
            if (!Files.isRegularFile(unrelated)) throw new AssertionError("unrelated mod was moved");

            // Already off: a second pass is a no-op.
            if (PhantomMods.setEnabled(root, false, ignored -> { })) {
                throw new AssertionError("parking an already-parked jar should do nothing");
            }

            if (!PhantomMods.setEnabled(root, true, ignored -> { })) {
                throw new AssertionError("expected the Phantom jar to be restored");
            }
            if (!Files.isRegularFile(client)) throw new AssertionError("Phantom jar was not restored");
            if (Files.exists(parked)) throw new AssertionError("parked copy still exists after restore");
            if (!Files.isRegularFile(userDisabled)) throw new AssertionError("user-disabled jar was re-enabled");

            System.out.println("PhantomModsTest PASS");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void writeJar(Path path, boolean phantom) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String entry : phantom
                    ? List.of("META-INF/neoforge.mods.toml", "com/phantom/client/PhantomClient.class")
                    : List.of("META-INF/MANIFEST.MF")) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.closeEntry();
            }
        }
    }
}
