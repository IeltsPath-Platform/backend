package com.ieltspath.library.application.usecase;
import com.ieltspath.search.*;
import com.ieltspath.library.application.port.VocabularySearchReader;
import com.ieltspath.library.application.result.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service @RequiredArgsConstructor
public class SearchAdminVocabularyUseCase {
    private final VocabularySearchReader reader;
    public CursorPage<CatalogItemResult> items(SearchRequest q,String principal,String lang,String cefr,UUID topic,UUID set,String status){
        return items(q,principal,lang,cefr,topic,set,status,null);
    }
    public CursorPage<CatalogItemResult> items(SearchRequest q,String principal,String lang,String cefr,UUID topic,UUID set,String status,String senseStatus){
        allowed(lang,Set.of("en","vi","all"),"Ngôn ngữ tìm kiếm không hợp lệ.");cefr(cefr);status(status);status(senseStatus);
        var sorts=set==null?Set.of("LEMMA_ASC","LEMMA_DESC","CREATED_DESC","CREATED_ASC"):Set.of("LEMMA_ASC","LEMMA_DESC","CREATED_DESC","CREATED_ASC","SET_ORDER_ASC");
        return reader.items(q.withSort("LEMMA_ASC",sorts),principal,lang==null?"all":lang,cefr,topic,set,status,senseStatus);
    }
    public CursorPage<VocabularyTopicResult> topics(SearchRequest q,String principal,String status){status(status);return reader.topics(q.withSort("ORDER_ASC",Set.of("ORDER_ASC","NAME_ASC","NAME_DESC","CODE_ASC","CODE_DESC")),principal,status);}
    public CursorPage<VocabularySetResult> sets(SearchRequest q,String principal,String kind,UUID topic,String status,String cefr){
        allowed(kind,Set.of("BAND","TOPIC"),"Loại bộ từ không hợp lệ.");status(status);cefr(cefr);
        return reader.sets(q.withSort("ORDER_ASC",Set.of("ORDER_ASC","NAME_ASC","NAME_DESC")),principal,kind,topic,status,cefr);
    }
    public List<VocabularyTopicResult> topicsByIds(List<UUID> ids){ids(ids);return reader.topicsByIds(ids);}
    public List<CatalogItemResult> itemsByIds(List<UUID> ids){ids(ids);return reader.itemsByIds(ids);}
    private static void ids(List<UUID> ids){if(ids==null||ids.isEmpty()||ids.size()>50||ids.stream().anyMatch(Objects::isNull))throw new InvalidSearchException("INVALID_FILTER","Vui lòng chọn từ 1 đến 50 bản ghi hợp lệ.");}
    private static void status(String status){allowed(status,Set.of("ACTIVE","INACTIVE"),"Trạng thái từ vựng không hợp lệ.");}
    private static void cefr(String cefr){allowed(cefr,Set.of("A1","A2","B1","B2","C1","C2"),"Trình độ từ vựng không hợp lệ.");}
    private static void allowed(String value,Set<String> allowed,String message){if(value!=null&&!allowed.contains(value))throw new InvalidSearchException("INVALID_FILTER",message);}
}
