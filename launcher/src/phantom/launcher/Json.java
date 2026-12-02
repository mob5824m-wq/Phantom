package phantom.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A tiny, dependency-free JSON parser and serializer. It supports the subset of
 * JSON used by launcher settings, Mojang version manifests and Microsoft auth
 * responses: objects, arrays, strings, numbers, booleans and null.
 */
public final class Json {
    private Json() {
    }

    public static Object parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("JSON text is null");
        }
        Parser parser = new Parser(text);
        Object value = parser.value();
        parser.whitespace();
        if (!parser.atEnd()) {
            throw new IllegalArgumentException("Unexpected trailing data at character " + parser.position());
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        throw new IllegalArgumentException("Expected a JSON object but got " + describe(value));
    }

    public static Map<String, Object> object(Map<String, Object> parent, String key) {
        Object value = parent == null ? null : parent.get(key);
        return value == null ? null : object(value);
    }

    public static List<Object> array(Object value) {
        if (value instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        throw new IllegalArgumentException("Expected a JSON array but got " + describe(value));
    }

    public static List<Object> array(Map<String, Object> parent, String key) {
        Object value = parent == null ? null : parent.get(key);
        return value == null ? new ArrayList<>() : array(value);
    }

    public static String string(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return fallback;
    }

    public static String string(Map<String, Object> parent, String key, String fallback) {
        return string(parent == null ? null : parent.get(key), fallback);
    }

    public static int integer(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static int integer(Map<String, Object> parent, String key, int fallback) {
        return integer(parent == null ? null : parent.get(key), fallback);
    }

    public static long longValue(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static long longValue(Map<String, Object> parent, String key, long fallback) {
        return longValue(parent == null ? null : parent.get(key), fallback);
    }

    public static boolean bool(Object value, boolean fallback) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String s) {
            return Boolean.parseBoolean(s.trim());
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return fallback;
    }

    public static boolean bool(Map<String, Object> parent, String key, boolean fallback) {
        return bool(parent == null ? null : parent.get(key), fallback);
    }

    @SuppressWarnings("unchecked")
    public static List<String> stringList(Object value) {
        if (value == null) return List.of();
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                result.add(string(item, ""));
            }
            return result;
        }
        return List.of();
    }

    public static List<String> stringList(Map<String, Object> parent, String key) {
        return stringList(parent == null ? null : parent.get(key));
    }

    public static String write(Object value) {
        StringBuilder out = new StringBuilder(256);
        writeValue(out, value);
        return out.toString();
    }

    private static void writeValue(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String s) {
            quote(out, s);
        } else if (value instanceof Boolean || value instanceof Number) {
            out.append(value);
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                quote(out, String.valueOf(entry.getKey()));
                out.append(':');
                writeValue(out, entry.getValue());
            }
            out.append('}');
        } else if (value instanceof Iterable<?> iterable) {
            out.append('[');
            boolean first = true;
            for (Object item : iterable) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                writeValue(out, item);
            }
            out.append(']');
        } else {
            quote(out, String.valueOf(value));
        }
    }

    private static void quote(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static String describe(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }

    private static final class Parser {
        private final String text;
        private int index;

        Parser(String text) {
            this.text = text;
        }

        boolean atEnd() {
            return index >= text.length();
        }

        int position() {
            return index;
        }

        void whitespace() {
            while (!atEnd()) {
                char c = text.charAt(index);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    index++;
                } else {
                    break;
                }
            }
        }

        Object value() {
            whitespace();
            if (atEnd()) {
                throw error("Unexpected end of JSON");
            }
            char c = text.charAt(index);
            return switch (c) {
                case '{' -> objectValue();
                case '[' -> arrayValue();
                case '"' -> stringValue();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> numberValue();
            };
        }

        private Object literal(String word, Object result) {
            if (!text.startsWith(word, index)) {
                throw error("Invalid literal");
            }
            index += word.length();
            return result;
        }

        private Map<String, Object> objectValue() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            whitespace();
            if (consume('}')) {
                return map;
            }
            while (true) {
                whitespace();
                if (atEnd() || text.charAt(index) != '"') {
                    throw error("Expected object key");
                }
                String key = stringValue();
                whitespace();
                expect(':');
                map.put(key, value());
                whitespace();
                if (consume('}')) {
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> arrayValue() {
            expect('[');
            List<Object> list = new ArrayList<>();
            whitespace();
            if (consume(']')) {
                return list;
            }
            while (true) {
                list.add(value());
                whitespace();
                if (consume(']')) {
                    return list;
                }
                expect(',');
            }
        }

        private String stringValue() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (!atEnd()) {
                char c = text.charAt(index++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\') {
                    if (atEnd()) {
                        throw error("Unterminated escape sequence");
                    }
                    char escape = text.charAt(index++);
                    switch (escape) {
                        case '"' -> out.append('"');
                        case '\\' -> out.append('\\');
                        case '/' -> out.append('/');
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'u' -> {
                            if (index + 4 > text.length()) {
                                throw error("Incomplete unicode escape");
                            }
                            String hex = text.substring(index, index + 4);
                            try {
                                out.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw error("Invalid unicode escape");
                            }
                            index += 4;
                        }
                        default -> throw error("Invalid escape: \\" + escape);
                    }
                } else if (c < 0x20) {
                    throw error("Unescaped control character in string");
                } else {
                    out.append(c);
                }
            }
            throw error("Unterminated string");
        }

        private Object numberValue() {
            int start = index;
            if (consume('-') || consume('+')) {
                // sign consumed
            }
            boolean decimal = false;
            while (!atEnd()) {
                char c = text.charAt(index);
                if (Character.isDigit(c)) {
                    index++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    decimal = true;
                    index++;
                } else {
                    break;
                }
            }
            if (start == index) {
                throw error("Invalid JSON value");
            }
            String number = text.substring(start, index);
            try {
                if (!decimal) {
                    return Long.parseLong(number);
                }
                return Double.parseDouble(number);
            } catch (NumberFormatException e) {
                try {
                    return Double.parseDouble(number);
                } catch (NumberFormatException ignored) {
                    throw error("Invalid number: " + number);
                }
            }
        }

        private boolean consume(char expected) {
            if (!atEnd() && text.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            if (!consume(expected)) {
                throw error("Expected '" + expected + "'");
            }
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at character " + index);
        }
    }
}
