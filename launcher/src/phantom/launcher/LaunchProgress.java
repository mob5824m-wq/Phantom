package phantom.launcher;

/** UI-facing launch progress. Messages may be encoded as {@code stage|detail}. */
public record LaunchProgress(int percent, String stage, String detail) {
    public static LaunchProgress of(int percent, String message) {
        if (message == null || message.isBlank()) {
            return new LaunchProgress(percent, "Preparing", "");
        }
        int separator = message.indexOf('|');
        if (separator < 0) {
            return new LaunchProgress(percent, message.trim(), "");
        }
        String stage = message.substring(0, separator).trim();
        String detail = message.substring(separator + 1).trim();
        return new LaunchProgress(percent, stage.isEmpty() ? "Preparing" : stage, detail);
    }

    public String display() {
        return detail == null || detail.isBlank() ? stage : stage + " — " + detail;
    }
}
