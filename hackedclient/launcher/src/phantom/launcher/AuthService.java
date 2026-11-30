package phantom.launcher;

import net.lenni0451.commons.httpclient.HttpClient;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.exception.MsaRequestException;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.model.MsaToken;
import net.raphimc.minecraftauth.msa.request.MsaDeviceCodeRequest;
import net.raphimc.minecraftauth.msa.request.MsaDeviceCodeTokenRequest;

import java.io.IOException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Microsoft device-code authentication for Minecraft: Java Edition, backed by MinecraftAuth.
 * No password is ever requested or stored. Only the resulting refresh token is handed back to the
 * caller for optional persistence.
 */
public final class AuthService {
    public static final String DEFAULT_CLIENT_ID = MsaConstants.JAVA_TITLE_ID;
    public static final String SCOPE = MsaConstants.SCOPE_TITLE_AUTH;

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile String clientId;

    public AuthService() {
        this(DEFAULT_CLIENT_ID);
    }

    public AuthService(String clientId) {
        setClientId(clientId);
    }

    public String clientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        String value = clientId == null ? "" : clientId.trim();
        this.clientId = value.isBlank() ? DEFAULT_CLIENT_ID : value;
    }

    public void cancel() {
        cancelled.set(true);
    }

    public boolean isCancelled() {
        return cancelled.get();
    }

    /** Starts a device-code sign-in and reports the code/URL as soon as Microsoft issues it. */
    public AuthResult loginDeviceCode(Consumer<DeviceCode> onCode) throws IOException {
        cancelled.set(false);
        HttpClient httpClient = MinecraftAuth.createHttpClient();
        MsaApplicationConfig appConfig = appConfig();
        try {
            MsaDeviceCode deviceCode = httpClient.executeAndHandle(new MsaDeviceCodeRequest(appConfig));
            if (onCode != null) {
                int expiresIn = (int) Math.max(30, (deviceCode.getExpireTimeMs() - System.currentTimeMillis()) / 1000L);
                onCode.accept(new DeviceCode(deviceCode.getUserCode(), deviceCode.getVerificationUri(), expiresIn));
            }
            MsaToken msaToken = pollDeviceCode(httpClient, appConfig, deviceCode);
            JavaAuthManager authManager = JavaAuthManager.create(httpClient).login(msaToken);
            return toAuthResult(authManager, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Sign-in interrupted", e);
        } catch (TimeoutException e) {
            throw new IOException("Sign-in timed out. Start a new login and enter the code again.", e);
        } catch (MsaRequestException e) {
            throw mapMsaException("Microsoft sign-in failed", e);
        } catch (RuntimeException e) {
            throw new IOException(cleanMessage(e), e);
        }
    }

    /** Exchanges a persisted refresh token for a fresh, in-memory session. */
    public AuthResult refresh(String refreshToken) throws IOException {
        cancelled.set(false);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IOException("No saved refresh token. Sign in with Microsoft first.");
        }
        HttpClient httpClient = MinecraftAuth.createHttpClient();
        try {
            JavaAuthManager authManager = JavaAuthManager.create(httpClient)
                    .msaApplicationConfig(appConfig())
                    .login(refreshToken);
            return toAuthResult(authManager, refreshToken);
        } catch (MsaRequestException e) {
            throw mapMsaException("Session refresh failed", e);
        } catch (RuntimeException e) {
            throw new IOException(cleanMessage(e), e);
        }
    }

    private MsaApplicationConfig appConfig() {
        return new MsaApplicationConfig(clientId, SCOPE);
    }

    private MsaToken pollDeviceCode(HttpClient httpClient, MsaApplicationConfig appConfig, MsaDeviceCode deviceCode)
            throws IOException, InterruptedException, TimeoutException {
        long deadline = deviceCode.getExpireTimeMs();
        while (true) {
            throwIfCancelled();
            if (System.currentTimeMillis() >= deadline || deviceCode.isExpired()) {
                throw new TimeoutException("Device code expired");
            }
            try {
                return httpClient.executeAndHandle(new MsaDeviceCodeTokenRequest(appConfig, deviceCode));
            } catch (MsaRequestException e) {
                String error = String.valueOf(e.getError());
                if ("authorization_pending".equals(error)) {
                    waitBeforePoll(deviceCode.getIntervalMs());
                } else if ("slow_down".equals(error)) {
                    waitBeforePoll(Math.min(30_000L, deviceCode.getIntervalMs() + 5_000L));
                } else if ("expired_token".equals(error)) {
                    throw new IOException("The device code expired. Start a new login and enter the fresh code.", e);
                } else if ("authorization_declined".equals(error) || "access_denied".equals(error)) {
                    throw new IOException("Sign-in was declined in the browser. Nothing was stored.", e);
                } else {
                    throw mapMsaException("Microsoft sign-in failed", e);
                }
            }
        }
    }

    private void waitBeforePoll(long millis) throws IOException, InterruptedException {
        long end = System.nanoTime() + Math.max(250L, millis) * 1_000_000L;
        while (System.nanoTime() < end) {
            throwIfCancelled();
            long remainingMs = Math.max(1L, (end - System.nanoTime()) / 1_000_000L);
            Thread.sleep(Math.min(250L, remainingMs));
        }
        throwIfCancelled();
    }

    private void throwIfCancelled() throws IOException {
        if (cancelled.get()) {
            throw new IOException("Sign-in cancelled");
        }
    }

    private AuthResult toAuthResult(JavaAuthManager authManager, String fallbackRefreshToken) throws IOException {
        try {
            authManager.getMinecraftToken().refreshIfExpired();
            authManager.getMinecraftProfile().refreshIfExpired();

            String refreshToken = authManager.getMsaToken().getCached() == null
                    ? fallbackRefreshToken
                    : authManager.getMsaToken().getCached().getRefreshToken();
            if (refreshToken == null || refreshToken.isBlank()) {
                refreshToken = fallbackRefreshToken;
            }

            String accessToken = authManager.getMinecraftToken().getUpToDate().getToken();
            String name = authManager.getMinecraftProfile().getUpToDate().getName();
            String uuid = authManager.getMinecraftProfile().getUpToDate().getId().toString().replace("-", "");
            String userHash = authManager.getJavaXstsToken().getUpToDate().getUserHash();
            long expiresAt = authManager.getMinecraftToken().getUpToDate().getExpireTimeMs();

            if (name == null || name.isBlank() || uuid.isBlank() || accessToken == null || accessToken.isBlank()) {
                throw new IOException("This Microsoft account does not own Minecraft: Java Edition or the profile is unavailable.");
            }
            return new AuthResult(name, uuid, accessToken, refreshToken, userHash, expiresAt);
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException(cleanMessage(e), e);
        }
    }

    private IOException mapMsaException(String prefix, MsaRequestException e) {
        String error = String.valueOf(e.getError());
        String description = e.getErrorMessage() == null || e.getErrorMessage().isBlank()
                ? cleanMessage(e)
                : e.getErrorMessage();
        if ("unauthorized_client".equals(error)) {
            return new IOException(prefix + ": Microsoft rejected OAuth client ID (" + clientId + "). "
                    + description
                    + " Set msClientId in launcher.json to a valid Microsoft OAuth client ID enabled for device-code Minecraft auth, then sign in again.", e);
        }
        if ("invalid_grant".equals(error)) {
            return new IOException(prefix + " (" + error + "). " + description
                    + " Use Sign in with Microsoft again.", e);
        }
        return new IOException(prefix + " (" + error + "). " + description, e);
    }

    private static String cleanMessage(Throwable t) {
        if (t == null) {
            return "Unknown error";
        }
        String message = t.getMessage();
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }

    /** Data shown to the user for the browser-based device-code approval. */
    public static final class DeviceCode {
        public final String userCode;
        public final String verificationUri;
        public final int expiresInSeconds;

        public DeviceCode(String userCode, String verificationUri, int expiresInSeconds) {
            this.userCode = userCode;
            this.verificationUri = verificationUri;
            this.expiresInSeconds = expiresInSeconds;
        }
    }
}
