package com.ieltspath.access.application.usecase;
import com.ieltspath.access.application.port.*;
import com.ieltspath.search.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesSearchEnrichmentTest {
    @Test void enrichesOnlyReturnedDirectoryIdsWithoutChangingOrderOrCursor(){
        var directory=mock(SaleDirectory.class);var reader=mock(KeySearchReader.class);
        var query=new SearchRequest("an",2,null,true,"NAME_ASC");UUID first=UUID.randomUUID(),second=UUID.randomUUID();
        when(directory.search(query,true)).thenAnswer(call->{
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new CursorPage<>(List.of(new SaleDirectory.SaleAccount(first,"An",true),new SaleDirectory.SaleAccount(second,"Anh",true)),2,true,"opaque-from-user",300L);
        });
        when(reader.holdings(List.of(first,second))).thenReturn(Map.of());
        var result=new SearchKeysUseCase(reader,directory).sales(query,true);
        assertThat(result.content()).extracting(KeyBatchUseCases.SaleView::id).containsExactly(first,second);
        assertThat(result.nextCursor()).isEqualTo("opaque-from-user");assertThat(result.totalElements()).isEqualTo(300);
        verify(reader).holdings(List.of(first,second));verifyNoMoreInteractions(reader);
    }
}
