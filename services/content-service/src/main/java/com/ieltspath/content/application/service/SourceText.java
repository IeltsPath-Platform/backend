package com.ieltspath.content.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** How a source text is kept with a draft: line ends folded and the ends trimmed, and its SHA-256 to tell a change. */
public final class SourceText {
    private SourceText() {
    }

    public static String normalize(String value) {
        return value == null ? null : value.replace("\r\n", "\n").replace('\r', '\n').strip();
    }

    public static int words(String normalized) {
        return normalized.isBlank() ? 0 : normalized.split("\\s+").length;
    }

    public static String sha256(String normalized) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
