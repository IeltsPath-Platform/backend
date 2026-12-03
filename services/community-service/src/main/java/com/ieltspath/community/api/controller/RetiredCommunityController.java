package com.ieltspath.community.api.controller;

import com.ieltspath.community.api.exception.FeatureRetiredException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes of the free-posting community that are no longer offered: writing and editing posts, image upload, comments,
 * mentions, bookmarks and content reports. Each answers 410 Gone so an older app shows a clear message; the stored
 * rows are kept. Remove this class once no supported client calls these paths.
 */
@RestController
@RequestMapping("/api/community")
@PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
public class RetiredCommunityController {

    @PostMapping({"/posts", "/media/images", "/reports", "/posts/{postId}/comments", "/posts/{postId}/bookmark"})
    public void retiredPost() {
        throw new FeatureRetiredException();
    }

    @PutMapping({"/posts/{id:[a-fA-F0-9\\-]{36}}", "/comments/{id}", "/comments/{id}/status",
            "/comments/{commentId}/reactions/{type}", "/admin/reports/{reportId}/decision"})
    public void retiredPut() {
        throw new FeatureRetiredException();
    }

    @GetMapping({"/posts/{postId}/comments", "/comments/{commentId}/replies", "/users/mention-suggestions",
            "/posts/bookmarked", "/admin/reports"})
    public void retiredGet() {
        throw new FeatureRetiredException();
    }

    @DeleteMapping({"/comments/{id}", "/comments/{commentId}/reactions/{type}", "/posts/{postId}/bookmark"})
    public void retiredDelete() {
        throw new FeatureRetiredException();
    }
}
