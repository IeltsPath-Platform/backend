package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.domain.exception.PackageVersionNotFoundException;
import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.content.domain.vo.AccessTier;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** No transaction: a published version does not change, and signing Premium audio calls the file storage. */
@Service
public class GetPackageVersionContentUseCase {
    private static final Logger log = LoggerFactory.getLogger(GetPackageVersionContentUseCase.class);

    private final LearningContentReader reader;
    private final MediaReferencePolicy mediaPolicy;
    private final MediaUrlResolver mediaUrls;

    @Autowired
    public GetPackageVersionContentUseCase(LearningContentReader reader, MediaReferencePolicy mediaPolicy,
                                           MediaUrlResolver mediaUrls) {
        this.reader = reader;
        this.mediaPolicy = mediaPolicy;
        this.mediaUrls = mediaUrls;
    }

    public GetPackageVersionContentUseCase(LearningContentReader reader, MediaReferencePolicy mediaPolicy) {
        this(reader, mediaPolicy, null);
    }

    public PackageVersionContentResult execute(UUID packageVersionId) {
        PackageVersionContentResult version = reader.publishedPackageVersion(packageVersionId)
                .orElseThrow(() -> new PackageVersionNotFoundException(packageVersionId));
        return version.withSections(version.sections().stream()
                .map(s -> s.audio() == null ? s : s.withAudio(playable(s.audio())))
                .map(s -> s.withItems(s.items().stream().map(item -> item.withImages(item.images().stream()
                        .map(image -> new PackageVersionContentResult.Image(image.mediaReference(),
                                mediaPolicy.resolve(AssetType.IMAGE, image.mediaReference()), image.altText()))
                        .toList())).toList()))
                .toList());
    }

    /** A recording that cannot be signed keeps its stable address, so the rest of the package stays readable. */
    private PackageVersionContentResult.SectionAudio playable(PackageVersionContentResult.SectionAudio audio) {
        String stable = mediaPolicy.resolve(AssetType.AUDIO, audio.mediaReference());
        if (mediaUrls == null || audio.accessTier() != AccessTier.PREMIUM) return audio.withUrls(stable, stable);
        try {
            return audio.withUrls(mediaUrls.resolve(AssetType.AUDIO, audio.mediaReference(), audio.accessTier(), true),
                    stable);
        } catch (RuntimeException unsigned) {
            log.warn("Premium audio could not be signed: asset={} error={}", audio.assetId(),
                    unsigned.getClass().getSimpleName());
            return audio.withUrls(stable, stable);
        }
    }
}
