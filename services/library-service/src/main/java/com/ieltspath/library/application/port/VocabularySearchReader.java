package com.ieltspath.library.application.port;
import com.ieltspath.search.*;
import com.ieltspath.library.application.result.*;
import java.util.*;

public interface VocabularySearchReader {
    default CursorPage<CatalogItemResult> items(SearchRequest query,String principal,String lang,String cefr,UUID topic,UUID set,String status) {
        return items(query,principal,lang,cefr,topic,set,status,null);
    }
    CursorPage<CatalogItemResult> items(SearchRequest query,String principal,String lang,String cefr,UUID topic,UUID set,String status,String senseStatus);
    CursorPage<VocabularyTopicResult> topics(SearchRequest query,String principal,String status);
    CursorPage<VocabularySetResult> sets(SearchRequest query,String principal,String kind,UUID topic,String status,String cefr);
    List<VocabularyTopicResult> topicsByIds(List<UUID> ids);
    List<CatalogItemResult> itemsByIds(List<UUID> ids);
}
