package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.AuthorPackageReader;
import com.ieltspath.content.application.result.AuthorPackageDetail;
import com.ieltspath.content.application.result.AuthorPackageResult;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.AssetType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Service
public class GetAuthorPackageUseCase {

    private final ContentPackageRepository contentPackageRepository;
    private final AuthorPackageReader reader;
    private final MediaUrlResolver mediaUrls;
    private final TransactionTemplate readOnly;

    public GetAuthorPackageUseCase(ContentPackageRepository contentPackageRepository, AuthorPackageReader reader,
                                   MediaUrlResolver mediaUrls, PlatformTransactionManager transactionManager) {
        this.contentPackageRepository = contentPackageRepository;
        this.reader = reader;
        this.mediaUrls = mediaUrls;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /** The package is read first; Premium audio is signed after the transaction, because signing calls storage. */
    public AuthorPackageDetail execute(UUID packageId) {
        AuthorPackageDetail stored = readOnly.execute(status -> new AuthorPackageDetail(
                AuthorPackageResult.of(contentPackageRepository.findById(packageId)
                        .orElseThrow(() -> new ContentPackageNotFoundException(packageId))),
                reader.extras(packageId)));
        return new AuthorPackageDetail(stored.pkg(), stored.extras().withAudioUrls(audio ->
                mediaUrls.resolve(AssetType.AUDIO, audio.mediaReference(), audio.accessTier(), true)));
    }
}
