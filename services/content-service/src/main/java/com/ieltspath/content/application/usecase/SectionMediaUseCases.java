package com.ieltspath.content.application.usecase;

import com.ieltspath.commonstorage.key.ObjectKeys;
import com.ieltspath.content.application.port.SectionMediaWriter;
import com.ieltspath.content.application.result.AuthorPackageExtras;
import com.ieltspath.content.domain.aggregate.ContentPackage;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.AccessTier;
import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.content.domain.vo.AudioKeys;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Sets and clears the passage and audio of a section of a draft version. */
@Service
@Transactional
public class SectionMediaUseCases {

    static final int MAX_PASSAGE_CHARS = 50_000;
    static final int MAX_TRANSCRIPT_CHARS = 50_000;
    static final int MAX_AUDIO_SECONDS = 7200;

    private final ContentPackageRepository packages;
    private final SectionMediaWriter writer;
    private final MediaReferencePolicy mediaPolicy;

    public SectionMediaUseCases(ContentPackageRepository packages, SectionMediaWriter writer,
                                MediaReferencePolicy mediaPolicy) {
        this.packages = packages;
        this.writer = writer;
        this.mediaPolicy = mediaPolicy;
    }

    /** @return the stored passage */
    public String setPassage(UUID packageId, UUID versionId, UUID sectionId, String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Nội dung đoạn văn không được để trống");
        }
        if (text.length() > MAX_PASSAGE_CHARS) {
            throw new IllegalArgumentException("Nội dung đoạn văn không được dài quá " + MAX_PASSAGE_CHARS + " ký tự");
        }
        writer.setPassage(draftSection(packageId, versionId, sectionId), text);
        return text;
    }

    public void clearPassage(UUID packageId, UUID versionId, UUID sectionId) {
        writer.clearPassage(draftSection(packageId, versionId, sectionId));
    }

    public AuthorPackageExtras.Audio setAudio(UUID packageId, UUID versionId, UUID sectionId, String mediaReference,
                                              Integer durationSeconds, String transcript) {
        ObjectKeys.requireSafe(mediaReference);
        if (durationSeconds == null || durationSeconds < 1 || durationSeconds > MAX_AUDIO_SECONDS) {
            throw new IllegalArgumentException("Thời lượng (giây) phải từ 1 đến " + MAX_AUDIO_SECONDS);
        }
        if (transcript != null && transcript.length() > MAX_TRANSCRIPT_CHARS) {
            throw new IllegalArgumentException("Bản chép lời không được dài quá " + MAX_TRANSCRIPT_CHARS + " ký tự");
        }
        UUID section = draftSection(packageId, versionId, sectionId);
        String storedTranscript = transcript == null || transcript.isBlank() ? null : transcript;
        UUID assetId = writer.setAudio(section, mediaReference, durationSeconds, storedTranscript);
        // A Premium recording gets no address here: signing calls storage and this transaction holds the package lock.
        // The editor reads the package again, which signs it.
        AccessTier tier = AudioKeys.isPremium(mediaReference) ? AccessTier.PREMIUM : AccessTier.PUBLIC;
        String url = null;
        if (tier == AccessTier.PUBLIC) {
            try {
                url = mediaPolicy.resolve(AssetType.AUDIO, mediaReference);
            } catch (RuntimeException unresolvable) {
                url = null;
            }
        }
        return new AuthorPackageExtras.Audio(assetId, mediaReference, url, durationSeconds, storedTranscript, tier);
    }

    public void clearAudio(UUID packageId, UUID versionId, UUID sectionId) {
        writer.clearAudio(draftSection(packageId, versionId, sectionId));
    }

    /** Locks the package so a media change cannot race a publication, and refuses anything but a draft section. */
    private UUID draftSection(UUID packageId, UUID versionId, UUID sectionId) {
        ContentPackage pkg = packages.findByIdForUpdate(packageId)
                .orElseThrow(() -> new ContentPackageNotFoundException(packageId));
        pkg.requireVersion(versionId).requireDraft();
        return pkg.requireSectionInVersion(versionId, sectionId).getId();
    }
}
