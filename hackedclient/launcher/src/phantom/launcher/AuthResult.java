package phantom.launcher;

/** In-memory Minecraft session. Only the refresh token is ever persisted. */
public final class AuthResult {
    public final String name;
    public final String uuid;
    public final String accessToken;
    public final String refreshToken;
    public final String userHash;
    public final long expiresAt;

    public AuthResult(String name, String uuid, String accessToken, String refreshToken,
                      String userHash, long expiresAt) {
        this.name = name == null ? "" : name;
        this.uuid = uuid == null ? "" : uuid;
        this.accessToken = accessToken == null ? "" : accessToken;
        this.refreshToken = refreshToken == null ? "" : refreshToken;
        this.userHash = userHash == null ? "" : userHash;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return expiresAt <= System.currentTimeMillis() + 15_000L;
    }
}
