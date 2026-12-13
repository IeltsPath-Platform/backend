package com.ieltspath.content.domain.vo;

/**
 * Where uploaded audio is filed. The prefix of a key says which bucket holds the file, so the tier of an attached
 * recording never depends on what a client claims.
 */
public final class AudioKeys {
    public static final String PUBLIC_PREFIX = "content-audio";
    public static final String PREMIUM_PREFIX = "content-audio-premium";

    private AudioKeys() {
    }

    public static boolean isPremium(String mediaReference) {
        return mediaReference != null && mediaReference.startsWith(PREMIUM_PREFIX + "/");
    }
}
