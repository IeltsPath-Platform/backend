package com.ieltspath.content.domain.aggregate;

import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.entity.ContentSection;
import com.ieltspath.content.domain.exception.ContentSectionNotFoundException;
import com.ieltspath.content.domain.exception.DraftVersionExistsException;
import com.ieltspath.content.domain.exception.InvalidPackageLessonException;
import com.ieltspath.content.domain.exception.PackageArchiveNotSupportedException;
import com.ieltspath.content.domain.exception.PlacementPoolLockedException;
import com.ieltspath.content.domain.exception.PackageVersionNotFoundException;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.domain.vo.PublicationStatus;

import java.time.Instant;
import java.util.*;

public class ContentPackage {
    private final UUID id;
    private String code;
    private String title;
    private PackageType packageType;
    private String requiredFeatureKey;
    private String sourceCode;
    private PublicationStatus status;
    private UUID currentPublishedVersionId;
    private final Instant createdAt;
    private Instant updatedAt;
    private final List<ContentPackageVersion> versions;
    private final UUID lessonId;
    private final UUID courseId;
    private final UUID topicId;
    private PlacementPool placementPool;

    /** {@code lessonId} makes a practice set part of that lesson's Practice; other package types have none. */
    public ContentPackage(UUID id, String code, String title, PackageType packageType,
                          String requiredFeatureKey, PublicationStatus status,
                          UUID currentPublishedVersionId, Instant createdAt, Instant updatedAt,
                          List<ContentPackageVersion> versions, UUID lessonId) {
        this(id, code, title, packageType, requiredFeatureKey, status, currentPublishedVersionId, createdAt, updatedAt,
                versions, lessonId, null);
    }

    public ContentPackage(UUID id, String code, String title, PackageType packageType,
                          String requiredFeatureKey, PublicationStatus status,
                          UUID currentPublishedVersionId, Instant createdAt, Instant updatedAt,
                          List<ContentPackageVersion> versions, UUID lessonId, UUID courseId) {
        this(id, code, title, packageType, requiredFeatureKey, status, currentPublishedVersionId, createdAt, updatedAt,
                versions, lessonId, courseId, null);
    }

    public ContentPackage(UUID id, String code, String title, PackageType packageType,
                          String requiredFeatureKey, PublicationStatus status,
                          UUID currentPublishedVersionId, Instant createdAt, Instant updatedAt,
                          List<ContentPackageVersion> versions, UUID lessonId, UUID courseId, String sourceCode) {
        this(id, code, title, packageType, requiredFeatureKey, status, currentPublishedVersionId, createdAt, updatedAt,
                versions, lessonId, courseId, sourceCode, null);
    }

    public ContentPackage(UUID id, String code, String title, PackageType packageType,
                          String requiredFeatureKey, PublicationStatus status,
                          UUID currentPublishedVersionId, Instant createdAt, Instant updatedAt,
                          List<ContentPackageVersion> versions, UUID lessonId, UUID courseId, String sourceCode,
                          UUID topicId) {
        this(id, code, title, packageType, requiredFeatureKey, status, currentPublishedVersionId, createdAt, updatedAt,
                versions, lessonId, courseId, sourceCode, topicId, null);
    }

    public ContentPackage(UUID id, String code, String title, PackageType packageType,
                          String requiredFeatureKey, PublicationStatus status,
                          UUID currentPublishedVersionId, Instant createdAt, Instant updatedAt,
                          List<ContentPackageVersion> versions, UUID lessonId, UUID courseId, String sourceCode,
                          UUID topicId, PlacementPool placementPool) {
        if (placementPool != null && packageType != PackageType.PLACEMENT_TEST) {
            throw new IllegalArgumentException("Nhóm đề xếp lớp chỉ dùng cho đề xếp lớp (PLACEMENT_TEST)");
        }
        this.placementPool = placementPool;
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.title = Objects.requireNonNull(title, "title must not be null");
        this.packageType = Objects.requireNonNull(packageType, "packageType must not be null");
        this.requiredFeatureKey = requiredFeatureKey;
        this.sourceCode = sourceCode;
        this.status = status != null ? status : PublicationStatus.DRAFT;
        this.currentPublishedVersionId = currentPublishedVersionId;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
        this.versions = versions != null ? new ArrayList<>(versions) : new ArrayList<>();
        if (lessonId != null && packageType != PackageType.PRACTICE_SET) {
            throw new InvalidPackageLessonException("Chỉ gói luyện tập (PRACTICE_SET) mới gắn vào bài học được");
        }
        this.lessonId = lessonId;
        if (packageType == PackageType.COURSE_TEST && courseId == null) {
            throw new IllegalArgumentException("Đề cuối khóa (COURSE_TEST) phải thuộc một khóa học");
        }
        this.courseId = courseId;
        this.topicId = topicId;
    }

    public static ContentPackage create(String code, String title, PackageType packageType, String requiredFeatureKey) {
        return create(code, title, packageType, requiredFeatureKey, null, null);
    }

    public static ContentPackage create(String code, String title, PackageType packageType, String requiredFeatureKey,
                                        UUID lessonId) {
        return create(code, title, packageType, requiredFeatureKey, lessonId, null);
    }

    public static ContentPackage create(String code, String title, PackageType packageType, String requiredFeatureKey,
                                        UUID lessonId, String sourceCode) {
        return create(code, title, packageType, requiredFeatureKey, lessonId, sourceCode, null);
    }

    public static ContentPackage create(String code, String title, PackageType packageType, String requiredFeatureKey,
                                        UUID lessonId, String sourceCode, PlacementPool placementPool) {
        Instant now = Instant.now();
        return new ContentPackage(UUID.randomUUID(), code, title, packageType, requiredFeatureKey,
                PublicationStatus.DRAFT, null, now, now, new ArrayList<>(), lessonId, null, sourceCode, null, placementPool);
    }

    /** A final test is bound to its topic or course when created and stays bound. */
    public static ContentPackage createFinalTest(String code, String title, PackageType packageType,
                                                 String requiredFeatureKey, UUID topicId, UUID courseId) {
        if (packageType == PackageType.TOPIC_TEST && topicId == null) {
            throw new IllegalArgumentException("Đề cuối chủ đề (TOPIC_TEST) phải thuộc một chủ đề");
        }
        Instant now = Instant.now();
        return new ContentPackage(UUID.randomUUID(), code, title, packageType, requiredFeatureKey,
                PublicationStatus.DRAFT, null, now, now, new ArrayList<>(), null, courseId, null, topicId);
    }

    public void publishVersion(UUID versionId) {
        Objects.requireNonNull(versionId, "versionId must not be null");
        boolean exists = versions.stream().anyMatch(v -> v.getId().equals(versionId));
        if (!exists) {
            throw new IllegalArgumentException("Phiên bản không thuộc gói: " + versionId);
        }
        this.currentPublishedVersionId = versionId;
        this.status = PublicationStatus.PUBLISHED;
        this.updatedAt = Instant.now();
    }

    public void rename(String newTitle) {
        if (newTitle == null || newTitle.isBlank()) {
            throw new IllegalArgumentException("Tiêu đề không được để trống");
        }
        this.title = newTitle.strip();
        this.updatedAt = Instant.now();
    }

    /** A null key makes the package free; the Premium key makes it Premium. Takes effect for learners at once. */
    public void changeRequiredFeatureKey(String newKey) {
        this.requiredFeatureKey = newKey;
        this.updatedAt = Instant.now();
    }

    /** Only a practice test has a source; a null source takes it out of the learner library. */
    public void changeSource(String newSourceCode) {
        if (packageType != PackageType.PRACTICE_TEST) {
            throw new IllegalArgumentException("Nguồn đề chỉ dùng cho đề luyện tập");
        }
        this.sourceCode = newSourceCode;
        this.updatedAt = Instant.now();
    }

    /** True while no version of the package has ever been published or archived. */
    public boolean neverPublished() {
        return currentPublishedVersionId == null && status == PublicationStatus.DRAFT
                && versions.stream().allMatch(v -> v.getStatus() == PublicationStatus.DRAFT);
    }

    /** The band pool of a placement test changes only before its first publication. */
    public void changePlacementPool(PlacementPool newPool) {
        if (packageType != PackageType.PLACEMENT_TEST) {
            throw new IllegalArgumentException("Kho band chỉ dùng cho đề đầu vào");
        }
        if (newPool == null) {
            throw new IllegalArgumentException("Chọn kho band cho đề đầu vào");
        }
        if (newPool == placementPool) return;
        if (!neverPublished()) {
            throw new PlacementPoolLockedException();
        }
        this.placementPool = newPool;
        this.updatedAt = Instant.now();
    }

    /** Practice tests, placement tests and mock tests can be hidden from learners and brought back. */
    public void archive() {
        requireArchivable();
        this.status = PublicationStatus.ARCHIVED;
        this.updatedAt = Instant.now();
    }

    /** Back to published when a version was published, otherwise to draft. */
    public void restore() {
        requireArchivable();
        this.status = currentPublishedVersionId != null ? PublicationStatus.PUBLISHED : PublicationStatus.DRAFT;
        this.updatedAt = Instant.now();
    }

    private void requireArchivable() {
        if (packageType != PackageType.PRACTICE_TEST && packageType != PackageType.PLACEMENT_TEST
                && packageType != PackageType.MOCK_TEST) {
            throw new PackageArchiveNotSupportedException();
        }
    }

    public void addVersion(ContentPackageVersion version) {
        this.versions.add(Objects.requireNonNull(version, "version must not be null"));
        this.updatedAt = Instant.now();
    }

    /** The version a new draft starts from: the one learners get, else the highest numbered one that is not a draft. */
    public Optional<ContentPackageVersion> copySourceVersion() {
        if (currentPublishedVersionId != null) {
            Optional<ContentPackageVersion> current = versions.stream()
                    .filter(v -> v.getId().equals(currentPublishedVersionId)).findFirst();
            if (current.isPresent()) return current;
        }
        return versions.stream().filter(v -> v.getStatus() != PublicationStatus.DRAFT)
                .max(Comparator.comparingInt(ContentPackageVersion::getVersionNumber));
    }

    /** Starts the next draft. A package has at most one draft; the number follows the highest existing version. */
    public ContentPackageVersion createDraftVersion(String rulesJson) {
        if (versions.stream().anyMatch(v -> v.getStatus() == PublicationStatus.DRAFT)) {
            throw new DraftVersionExistsException();
        }
        int next = versions.stream().mapToInt(ContentPackageVersion::getVersionNumber).max().orElse(0) + 1;
        ContentPackageVersion draft = ContentPackageVersion.create(id, next, rulesJson);
        addVersion(draft);
        return draft;
    }

    /**
     * A section named in a version's path must belong to that version. A section of another version of this package is
     * a bad request, while one that exists nowhere is not found.
     */
    public ContentSection requireSectionInVersion(UUID versionId, UUID sectionId) {
        ContentPackageVersion version = requireVersion(versionId);
        if (version.getSections().stream().anyMatch(s -> s.getId().equals(sectionId))) {
            return version.requireSection(sectionId);
        }
        boolean elsewhere = versions.stream()
                .anyMatch(v -> v.getSections().stream().anyMatch(s -> s.getId().equals(sectionId)));
        if (elsewhere) {
            throw new IllegalArgumentException("Phần " + sectionId + " không thuộc phiên bản " + versionId);
        }
        throw new ContentSectionNotFoundException(sectionId);
    }

    public ContentPackageVersion requireVersion(UUID versionId) {
        return versions.stream()
                .filter(version -> version.getId().equals(versionId))
                .findFirst()
                .orElseThrow(() -> new PackageVersionNotFoundException(versionId));
    }

    public UUID getId() { return id; }
    public UUID getLessonId() { return lessonId; }
    public UUID getCourseId() { return courseId; }
    public UUID getTopicId() { return topicId; }
    public PlacementPool getPlacementPool() { return placementPool; }
    public String getCode() { return code; }
    public String getTitle() { return title; }
    public PackageType getPackageType() { return packageType; }

    public String getRequiredFeatureKey() {
        return requiredFeatureKey;
    }
    public String getSourceCode() { return sourceCode; }
    public PublicationStatus getStatus() { return status; }
    public UUID getCurrentPublishedVersionId() { return currentPublishedVersionId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<ContentPackageVersion> getVersions() { return Collections.unmodifiableList(versions); }
}
