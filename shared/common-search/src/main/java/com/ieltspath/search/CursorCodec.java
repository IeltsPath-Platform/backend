package com.ieltspath.search;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Signed, expiring continuation keys bound to a resource, filters and the current caller. */
public final class CursorCodec {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private final byte[] key;
    private final Clock clock;
    private final Duration lifetime;

    public CursorCodec(byte[] key, Clock clock, Duration lifetime) {
        if (key == null || key.length < 32 || clock == null || lifetime == null
                || lifetime.isNegative() || lifetime.isZero()) {
            throw new IllegalArgumentException("Cấu hình mốc tải thêm không hợp lệ.");
        }
        this.key = key.clone();
        this.clock = clock;
        this.lifetime = lifetime;
    }

    /** Derives a purpose/service-specific key; issued cursors cannot be used as authentication tokens. */
    public static CursorCodec fromSecret(String secret, String service) {
        return fromSecret(secret, service, Clock.systemUTC(), Duration.ofMinutes(30));
    }

    public static CursorCodec fromSecret(String secret, String service, Clock clock, Duration lifetime) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32 || service == null || service.isBlank()) {
            throw new IllegalArgumentException("Chưa cấu hình khóa bảo vệ mốc tải thêm.");
        }
        byte[] derived = mac(secret.getBytes(StandardCharsets.UTF_8),
                ("ieltspath/admin-search/cursor/v1/" + service).getBytes(StandardCharsets.UTF_8));
        return new CursorCodec(derived, clock, lifetime);
    }

    public String encode(String scope, List<String> keys) {
        if (keys.isEmpty() || keys.size() > 16 || keys.stream().anyMatch(k -> k == null || k.length() > 1024)) {
            throw new IllegalArgumentException("Khóa phân trang không hợp lệ.");
        }
        try {
            var buffer = new ByteArrayOutputStream();
            try (var out = new DataOutputStream(buffer)) {
                out.writeByte(1);
                out.writeLong(clock.instant().plus(lifetime).getEpochSecond());
                out.write(hash(scope));
                out.writeByte(keys.size());
                for (String value : keys) out.writeUTF(value);
            }
            byte[] payload = buffer.toByteArray();
            String token = ENCODER.encodeToString(payload) + "." + ENCODER.encodeToString(mac(key, payload));
            if (token.length() > 8192) throw new IllegalArgumentException("Khóa phân trang quá dài.");
            return token;
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Không thể tạo mốc tải thêm.", failure);
        }
    }

    public List<String> decode(String cursor, String scope) {
        if (cursor == null || cursor.isBlank()) return List.of();
        try {
            if (cursor.length() > 8192) throw invalid();
            String[] parts = cursor.split("\\.", -1);
            if (parts.length != 2) throw invalid();
            byte[] payload = DECODER.decode(parts[0]);
            if (!MessageDigest.isEqual(mac(key, payload), DECODER.decode(parts[1]))) throw invalid();
            try (var in = new DataInputStream(new ByteArrayInputStream(payload))) {
                if (in.readUnsignedByte() != 1) throw invalid();
                long expiresAt = in.readLong();
                if (!MessageDigest.isEqual(hash(scope), in.readNBytes(32))) throw invalid();
                if (expiresAt <= clock.instant().getEpochSecond()) {
                    throw new InvalidSearchException("CURSOR_EXPIRED", "Mốc tải thêm đã hết hạn. Vui lòng tải lại danh sách.");
                }
                int count = in.readUnsignedByte();
                if (count < 1 || count > 16) throw invalid();
                List<String> keys = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    String value = in.readUTF();
                    if (value.length() > 1024) throw invalid();
                    keys.add(value);
                }
                if (in.available() != 0) throw invalid();
                return List.copyOf(keys);
            }
        } catch (InvalidSearchException failure) {
            throw failure;
        } catch (IllegalArgumentException | java.io.IOException failure) {
            throw invalid();
        }
    }

    private static InvalidSearchException invalid() {
        return new InvalidSearchException("INVALID_CURSOR", "Mốc tải thêm không hợp lệ. Vui lòng tải lại danh sách.");
    }

    private static byte[] hash(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static byte[] mac(byte[] key, byte[] value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(value);
        } catch (java.security.GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
