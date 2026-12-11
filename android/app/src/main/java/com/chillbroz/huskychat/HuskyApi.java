package com.chillbroz.huskychat;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

final class HuskyApi {
    private static final String COOKIE = "__Host-husky-session";
    private static final String KEY_ALIAS = "husky-session-v1";
    private static final Pattern SESSION = Pattern.compile(
        "^" + COOKIE + "=([a-zA-Z0-9_.-]{1,512})(?:;|$)");
    private final SharedPreferences settings;
    private final String host;

    HuskyApi(Context context, String host) {
        settings = context.getSharedPreferences("husky", Context.MODE_PRIVATE);
        this.host = normalizeHost(host);
    }

    static String normalizeHost(String value) {
        URI uri = URI.create(value.trim());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
            || uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
            || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("Enter the HTTPS address of the Husky server.");
        }
        return "https://" + uri.getRawAuthority().toLowerCase(Locale.ROOT);
    }

    String host() {
        return host;
    }

    boolean hasSavedSession() {
        return host.equals(settings.getString("session_host", ""))
            && settings.contains("session") && settings.contains("session_iv");
    }

    JSONObject request(String method, String path, JSONObject body) throws Exception {
        return request(method, path, body, null);
    }

    JSONObject request(String method, String path, JSONObject body, String adminKey) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) URI.create(host + "/api/" + path)
            .toURL().openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            String token = readSession();
            if (token != null) connection.setRequestProperty("Cookie", COOKIE + "=" + token);
            if (adminKey != null && !adminKey.isEmpty()) connection.setRequestProperty("X-Admin-Key", adminKey);
            if (body != null) {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (var output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            for (var entry : connection.getHeaderFields().entrySet()) {
                if (!"Set-Cookie".equalsIgnoreCase(entry.getKey())) continue;
                for (String value : entry.getValue()) {
                    Matcher match = SESSION.matcher(value);
                    if (match.find() && !match.group(1).equals(token)) saveSession(match.group(1));
                }
            }
            try (InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                JSONObject data = new JSONObject();
                if (stream != null) {
                    byte[] bytes = readResponse(stream);
                    if (bytes.length > 0) {
                        try {
                            data = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
                        } catch (org.json.JSONException invalidResponse) {
                            throw new IOException("This address did not return a Husky API response.");
                        }
                    }
                }
                if (status < 200 || status >= 300) {
                    throw new ApiException(status, data.optString("error", "Request failed (" + status + ")."));
                }
                return data;
            }
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] readResponse(InputStream stream) throws IOException {
        var output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            if (output.size() + count > 2_000_000) throw new IOException("Husky server response is too large.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    void forgetSession() {
        settings.edit().remove("session").remove("session_iv").remove("session_host").apply();
    }

    private SecretKey sessionKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
        return generator.generateKey();
    }

    private String readSession() throws Exception {
        String saved = settings.getString("session", null);
        String iv = settings.getString("session_iv", null);
        if (saved == null || iv == null || !host.equals(settings.getString("session_host", ""))) return null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, sessionKey(), new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            cipher.updateAAD(host.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(Base64.decode(saved, Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (java.security.GeneralSecurityException | IllegalArgumentException unusableSession) {
            forgetSession();
            return null;
        }
    }

    private void saveSession(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, sessionKey());
        cipher.updateAAD(host.getBytes(StandardCharsets.UTF_8));
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        settings.edit()
            .putString("session", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("session_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
            .putString("session_host", host)
            .apply();
    }

    static final class ApiException extends IOException {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
