package com.ieltspath.library.domain.exception;

import java.util.UUID;

public class VideoNotFoundException extends ContentDomainException {
    public VideoNotFoundException(UUID id) {
        super("Không tìm thấy video học tập");
    }

    public VideoNotFoundException(String youtubeVideoId) {
        super("Không tìm thấy video học tập");
    }
}
