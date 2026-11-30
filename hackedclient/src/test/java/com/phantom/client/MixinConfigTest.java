package com.phantom.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke test for runtime injection metadata: the mixin config must be valid, every listed
 * mixin must actually carry {@code @Mixin}, and every {@code @Inject} must point at a method
 * that exists on one of the declared target classes.
 *
 * <p>Sponge's {@code @Mixin} annotation has CLASS retention, so class files are inspected
 * with ASM; {@code @Inject} has RUNTIME retention but is read the same way for consistency.
 * Minecraft target classes are only loaded when the JVM can provide them - otherwise the
 * test falls back to validating the annotation metadata itself.</p>
 */
class MixinConfigTest {

    private static final String CONFIG_RESOURCE = "phantom.mixins.json";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT_ANNOTATION = "Lorg/spongepowered/asm/mixin/injection/Inject;";

    @Test
    void mixinConfigListsRealMixinClasses() throws IOException {
        JsonObject config = readConfig();

        assertTrue(config.has("required") && config.get("required").getAsBoolean());
        assertTrue(config.has("package") && !config.get("package").getAsString().isBlank());
        assertEquals("JAVA_21", config.get("compatibilityLevel").getAsString());
        assertTrue(config.has("mixins") && config.get("mixins").isJsonArray());
        assertTrue(config.has("client") && config.get("client").isJsonArray());
        JsonObject injectors = config.getAsJsonObject("injectors");
        assertNotNull(injectors, "injectors configuration is required");
        assertNotNull(injectors.get("defaultRequire"), "'defaultRequire' is required");

        List<String> mixins = mixinClassNames(config);
        assertFalse(mixins.isEmpty(), "at least one mixin must be configured");
        for (String binaryName : mixins) {
            Collector collector = readMixinClass(binaryName);
            assertTrue(collector.hasMixin, binaryName + " must carry @Mixin");
            assertFalse(collector.targets.isEmpty(), binaryName + " must declare a mixin target");
        }
    }

    @Test
    void injectedMethodsExistOnTargetClasses() throws IOException {
        JsonObject config = readConfig();
        int checked = 0;

        for (String binaryName : mixinClassNames(config)) {
            Collector collector = readMixinClass(binaryName);
            for (String spec : collector.injectMethods) {
                checked++;
                MethodSpec method = parseSpec(spec);
                assertNotNull(method, "Unparseable @Inject method in " + binaryName + ": " + spec);

                List<Class<?>> targets = new ArrayList<>();
                for (String target : collector.targets) {
                    Class<?> loaded = tryLoad(target);
                    if (loaded != null) targets.add(loaded);
                }

                if (targets.isEmpty()) {
                    // Reflection is unavailable (Minecraft classes are not on this JVM's
                    // classpath): still verify that the annotation metadata is well formed.
                    assertTrue(method.name.matches("[A-Za-z_$][A-Za-z0-9_$]*"),
                            "Invalid injected method name: " + spec);
                    if (method.descriptor != null) descriptorParameters(method.descriptor);
                    continue;
                }

                Boolean found = null;
                for (Class<?> target : targets) {
                    Boolean result = methodExists(target, method);
                    if (Boolean.TRUE.equals(result)) {
                        found = true;
                        break;
                    }
                    if (result != null) found = false;
                }

                if (found == null) {
                    // Target class loaded but reflection on its methods failed; fall back to metadata.
                    assertTrue(method.name.matches("[A-Za-z_$][A-Za-z0-9_$]*"),
                            "Invalid injected method name: " + spec);
                    if (method.descriptor != null) descriptorParameters(method.descriptor);
                } else {
                    assertTrue(found, () -> "No method matching '" + spec + "' on " + collector.targets);
                }
            }
        }
        assertTrue(checked > 0, "at least one @Inject should be checked");
    }

    private static JsonObject readConfig() throws IOException {
        ClassLoader loader = classLoader();
        try (InputStream in = loader.getResourceAsStream(CONFIG_RESOURCE)) {
            assertNotNull(in, CONFIG_RESOURCE + " is missing from the test classpath");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> mixinClassNames(JsonObject config) {
        String packageName = config.get("package").getAsString();
        List<String> names = new ArrayList<>();
        for (String key : List.of("mixins", "client")) {
            JsonArray array = config.getAsJsonArray(key);
            assertNotNull(array, "'" + key + "' must be an array");
            for (JsonElement element : array) {
                names.add(packageName + "." + element.getAsString());
            }
        }
        return names;
    }

    private static Collector readMixinClass(String binaryName) throws IOException {
        String resource = binaryName.replace('.', '/') + ".class";
        try (InputStream in = classLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "Compiled mixin class not found: " + binaryName);
            Collector collector = new Collector();
            new ClassReader(in.readAllBytes()).accept(collector,
                    ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return collector;
        }
    }

    private static ClassLoader classLoader() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        return context != null ? context : MixinConfigTest.class.getClassLoader();
    }

    private static Class<?> tryLoad(String binaryName) {
        try {
            return Class.forName(binaryName, false, classLoader());
        } catch (ClassNotFoundException | LinkageError | SecurityException e) {
            return null;
        }
    }

    /** {@code true} when present, {@code false} when absent, {@code null} when reflection failed. */
    private static Boolean methodExists(Class<?> target, MethodSpec spec) {
        for (Class<?> type = target; type != null && type != Object.class; type = type.getSuperclass()) {
            Method[] methods;
            try {
                methods = type.getDeclaredMethods();
            } catch (LinkageError | SecurityException e) {
                return null;
            }
            for (Method method : methods) {
                if (!method.getName().equals(spec.name)) continue;
                if (spec.parameters == null) return true; // name-only injection selector
                if (method.getParameterCount() != spec.parameters.size()) continue;
                Class<?>[] actual = method.getParameterTypes();
                boolean matches = true;
                for (int i = 0; i < actual.length; i++) {
                    if (!parameterMatches(actual[i], spec.parameters.get(i))) {
                        matches = false;
                        break;
                    }
                }
                if (matches) return true;
            }
        }
        return false;
    }

    private static boolean parameterMatches(Class<?> actual, String expected) {
        String actualName = actual.getSimpleName();
        String expectedName = expected;
        if (expectedName.endsWith("[]")) {
            if (!actualName.endsWith("[]")) return false;
            expectedName = expectedName.substring(0, expectedName.length() - 2);
            actualName = actualName.substring(0, actualName.length() - 2);
        }
        return expectedName.equals(actualName) || actual.getName().endsWith("." + expectedName);
    }

    private static MethodSpec parseSpec(String spec) {
        String trimmed = spec.trim();
        int open = trimmed.indexOf('(');
        if (open < 0) {
            return trimmed.matches("[A-Za-z_$][A-Za-z0-9_$]*") ? new MethodSpec(trimmed, null, null) : null;
        }
        int close = trimmed.indexOf(')', open + 1);
        if (close < 0) return null;
        String name = trimmed.substring(0, open).trim();
        if (!name.matches("[A-Za-z_$][A-Za-z0-9_$]*")) return null;
        String descriptor = trimmed.substring(open, close + 1);
        try {
            return new MethodSpec(name, descriptor, descriptorParameters(descriptor));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Parses a JVM method descriptor and returns the simple name of each parameter type. */
    private static List<String> descriptorParameters(String descriptor) {
        int close = descriptor.indexOf(')');
        if (!descriptor.startsWith("(") || close < 0) {
            throw new IllegalArgumentException("Malformed descriptor: " + descriptor);
        }
        List<String> parameters = new ArrayList<>();
        int index = 1;
        while (index < close) {
            int dimensions = 0;
            while (index < close && descriptor.charAt(index) == '[') {
                dimensions++;
                index++;
            }
            if (index >= close) throw new IllegalArgumentException("Malformed descriptor: " + descriptor);
            char kind = descriptor.charAt(index++);
            String simple;
            if (kind == 'L') {
                int end = descriptor.indexOf(';', index);
                if (end < 0 || end > close) throw new IllegalArgumentException("Malformed descriptor: " + descriptor);
                String internal = descriptor.substring(index, end);
                simple = internal.substring(internal.lastIndexOf('/') + 1);
                index = end + 1;
            } else if ("BCDFIJSZ".indexOf(kind) >= 0) {
                simple = switch (kind) {
                    case 'B' -> "byte";
                    case 'C' -> "char";
                    case 'D' -> "double";
                    case 'F' -> "float";
                    case 'I' -> "int";
                    case 'J' -> "long";
                    case 'S' -> "short";
                    default -> "boolean";
                };
            } else {
                throw new IllegalArgumentException("Malformed descriptor: " + descriptor);
            }
            parameters.add(simple + "[]".repeat(dimensions));
        }
        return parameters;
    }

    private record MethodSpec(String name, String descriptor, List<String> parameters) {
    }

    /** Collects class-level {@code @Mixin} and method-level {@code @Inject} metadata. */
    private static final class Collector extends ClassVisitor {
        boolean hasMixin;
        final Set<String> targets = new LinkedHashSet<>();
        final List<String> injectMethods = new ArrayList<>();

        Collector() {
            super(Opcodes.ASM9);
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (!MIXIN_ANNOTATION.equals(descriptor)) return null;
            hasMixin = true;
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override
                public void visit(String name, Object value) {
                    if ("targets".equals(name) && value instanceof String target) {
                        targets.add(normalize(target));
                    }
                }

                @Override
                public AnnotationVisitor visitArray(String name) {
                    if ("targets".equals(name)) return stringCollector(targets);
                    if ("value".equals(name)) return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visit(String name, Object value) {
                            if (value instanceof Type type && type.getSort() == Type.OBJECT) {
                                targets.add(type.getInternalName().replace('/', '.'));
                            }
                        }
                    };
                    return null;
                }
            };
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor,
                                         String signature, String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                    if (!INJECT_ANNOTATION.equals(annotation)) return null;
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitArray(String name) {
                            return "method".equals(name) ? stringCollector(injectMethods) : null;
                        }
                    };
                }
            };
        }

        private static AnnotationVisitor stringCollector(Collection<String> destination) {
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override
                public void visit(String name, Object value) {
                    if (value instanceof String text) destination.add(text);
                }
            };
        }

        private static String normalize(String name) {
            return name.trim().replace('/', '.');
        }
    }
}
