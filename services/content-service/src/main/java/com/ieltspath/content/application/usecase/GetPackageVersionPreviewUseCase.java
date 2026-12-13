package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.PackageVersionPreviewResult;
import com.ieltspath.content.domain.aggregate.ContentPackage;
import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.exception.PackageVersionNotFoundException;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.AssetType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

@Service
public class GetPackageVersionPreviewUseCase {
    private final ContentPackageRepository packages;
    private final LearningContentReader contentReader;
    private final MediaUrlResolver mediaUrls;
    private final TransactionTemplate readOnly;

    public GetPackageVersionPreviewUseCase(ContentPackageRepository packages, LearningContentReader contentReader,
                                           MediaUrlResolver mediaUrls, PlatformTransactionManager transactionManager) {
        this.packages = packages;
        this.contentReader = contentReader;
        this.mediaUrls = mediaUrls;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    private record Loaded(UUID versionId, PackageVersionContentResult source) {}

    /** The version is read first; Premium audio is signed after the transaction, because signing calls storage. */
    public PackageVersionPreviewResult execute(UUID packageId, UUID versionId) {
        Loaded loaded = readOnly.execute(status -> load(packageId, versionId));
        return preview(packageId, loaded.versionId(), loaded.source());
    }

    private Loaded load(UUID packageId, UUID versionId) {
        ContentPackage pkg = packages.findById(packageId)
                .orElseThrow(() -> new ContentPackageNotFoundException(packageId));
        ContentPackageVersion target = pkg.getVersions().stream().filter(v -> v.getId().equals(versionId))
                .findFirst().orElseThrow(() -> new InvalidContentStateException(
                        "Phiên bản " + versionId + " không thuộc gói " + packageId));
        PackageVersionContentResult source = contentReader.packageVersionContent(versionId)
                .orElseThrow(() -> new PackageVersionNotFoundException(versionId));
        if (!packageId.equals(source.packageId())) {
            throw new InvalidContentStateException("Phiên bản không thuộc gói được yêu cầu");
        }
        return new Loaded(target.getId(), source);
    }

    private PackageVersionPreviewResult preview(UUID packageId, UUID versionId, PackageVersionContentResult source) {

        List<PackageVersionPreviewResult.Section> sections = source.sections().stream().map(section ->
                new PackageVersionPreviewResult.Section(section.sectionId(), section.title(), section.skill(),
                        section.instructions(), section.sortOrder(), section.passage(),
                        section.audio() == null ? null : new PackageVersionPreviewResult.Audio(
                                section.audio().assetId(), mediaUrls.resolve(AssetType.AUDIO,
                                section.audio().mediaReference(), section.audio().accessTier(), true),
                                section.audio().durationSeconds()),
                        section.items().stream().map(item -> new PackageVersionPreviewResult.Item(
                                item.questionVersionId(), item.sortOrder(), item.stem(), item.optionsJson(),
                                item.hint(), item.maxScore(), item.knowledgePointMappings())).toList())).toList();
        List<PackageVersionPreviewResult.SectionAnswers> answers = source.sections().stream().map(section ->
                new PackageVersionPreviewResult.SectionAnswers(section.sectionId(),
                        section.audio() == null ? null : section.audio().transcript(),
                        section.items().stream().map(item -> new PackageVersionPreviewResult.ItemAnswer(
                                item.questionVersionId(), item.answerSpecJson(), item.explanation(), item.hint()))
                                .toList())).toList();
        return new PackageVersionPreviewResult(versionId, packageId, source.packageType(), source.topicId(),
                source.rulesJson(), sections, answers);
    }
}
