package com.ieltspath.library.infrastructure.persistence;

import com.ieltspath.library.application.query.NotebookQuery;
import com.ieltspath.library.domain.vo.UnderstandingLevel;
import com.ieltspath.library.infrastructure.adapter.VocabularyNotebookJdbcAdapter;
import com.ieltspath.library.infrastructure.adapter.VocabularyCatalogJdbcAdapter;
import com.ieltspath.library.application.query.CatalogBrowseQuery;
import com.ieltspath.library.application.query.PageQuery;
import com.ieltspath.library.domain.vo.CefrLevel;
import com.ieltspath.library.domain.vo.VocabularySetKind;
import com.ieltspath.library.infrastructure.adapter.VocabularyProgressJdbcAdapter;
import com.ieltspath.commonstorage.ObjectStorage;
import com.ieltspath.library.application.port.FlashcardImageStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@JdbcTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({VocabularyNotebookJdbcAdapter.class, VocabularyCatalogJdbcAdapter.class, VocabularyProgressJdbcAdapter.class,
        com.ieltspath.library.infrastructure.adapter.VocabularyAudioUrlResolver.class,
        com.ieltspath.library.application.usecase.VocabularyCatalogUseCase.class})
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@TestPropertySource(properties = {"spring.flyway.enabled=true", "spring.cloud.config.enabled=false", "eureka.client.enabled=false"})
class VocabularyNotebookJdbcIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    @Autowired JdbcTemplate jdbc;
    @Autowired VocabularyNotebookJdbcAdapter adapter;
    @Autowired com.ieltspath.library.application.usecase.VocabularyCatalogUseCase catalog;
    @Autowired VocabularyProgressJdbcAdapter progress;
    @Autowired VocabularyCatalogJdbcAdapter catalogStore;
    @MockBean FlashcardImageStorage imageStorage;
    @MockBean ObjectStorage objectStorage;

    @DynamicPropertySource static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test void filtersAndPagesInSqlAndAggregatesSummary() {
        UUID user = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        UUID sense = UUID.randomUUID();
        UUID card = UUID.randomUUID();
        Instant now = Instant.parse("2026-10-26T10:00:00Z");
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status) values(?,?,?,'ACTIVE')", item, "apple", "apple");
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,english_definition,example_sentence,status) values(?,?,'NOUN',?,?,?,'ACTIVE')",
                sense, item, "quả táo", "a fruit", "An apple.");
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,source_reference_id,front,back,status,leitner_box,created_at,next_review_at,last_reviewed_at,review_count) values(?,?,'VOCABULARY_SENSE',?,?,?,?,'ACTIVE',3,?,?,?,2)",
                card, user, sense, sense, "apple", "quả táo", java.sql.Timestamp.from(now.minusSeconds(2 * 86400L)),
                java.sql.Timestamp.from(now.minusSeconds(1)), java.sql.Timestamp.from(now.minusSeconds(3600)));

        var page = adapter.findEntries(user, new NotebookQuery("app", List.of(UnderstandingLevel.LEARNING), true, "WEAKEST", 0, 10), now);
        assertEquals(1, page.total());
        assertEquals("apple", page.items().getFirst().lemma());
        assertEquals(UnderstandingLevel.LEARNING, page.items().getFirst().level());
        var summary = adapter.summarize(user, now, LocalDate.of(2026, 10, 26).atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(),
                LocalDate.of(2026, 10, 27).atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
        assertEquals(1, summary.total());
        assertEquals(1, summary.learning());
        assertEquals(1, summary.dueNow());
        assertEquals(1, summary.reviewedToday());
        assertEquals(1, summary.learnedCount());
        assertTrue(summary.catalogTotal() > 0);
        assertEquals(List.of(sense), adapter.findSavedSenseIds(user, List.of(sense)));
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () -> jdbc.update(
                "insert into flashcards(id,user_id,source_type,vocabulary_sense_id,front,back,status) values(?,?,'VOCABULARY_SENSE',?,?,?,'ACTIVE')",
                UUID.randomUUID(), user, sense, "apple", "meaning"));
    }

    @Test void notebookResolvesPreferredAudioKeyAndKeepsLegacyHttps() {
        UUID user = UUID.randomUUID();
        UUID item = UUID.randomUUID(), sense = UUID.randomUUID(), card = UUID.randomUUID();
        String key = "vocabulary/pronunciation/us/preferred.mp3";
        String url = "https://storage.example/storage/v1/object/public/media/" + key;
        when(objectStorage.publicUrl("media", key)).thenReturn(url);
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,audio_us_reference,audio_uk_reference,pronunciation_audio_reference) values(?,?,?,'ACTIVE',?,?,?)",
                item, "preferred", "preferred", key, "vocabulary/pronunciation/uk/other.mp3", "https://legacy.example/old.mp3");
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status) values(?,?,'NOUN','nghĩa','Example.','ACTIVE')",
                sense, item);
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,front,back,status) values(?,?,'VOCABULARY_SENSE',?,?,'meaning','ACTIVE')",
                card, user, sense, "preferred");

        var entry = adapter.findEntry(user, card).orElseThrow();

        assertEquals(url, entry.pronunciationAudioReference());

        UUID legacyItem = UUID.randomUUID(), legacySense = UUID.randomUUID(), legacyCard = UUID.randomUUID();
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,pronunciation_audio_reference) values(?,?,?,'ACTIVE',?)",
                legacyItem, "legacy audio", "legacy audio", "https://legacy.example/audio.mp3");
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status) values(?,?,'NOUN','nghĩa','Example.','ACTIVE')",
                legacySense, legacyItem);
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,front,back,status) values(?,?,'VOCABULARY_SENSE',?,?,'meaning','ACTIVE')",
                legacyCard, user, legacySense, "legacy audio");
        assertEquals("https://legacy.example/audio.mp3", adapter.findEntry(user, legacyCard).orElseThrow().pronunciationAudioReference());
    }

    @Test void overviewCountsPartitionThePersonalNotebookAndExcludeNewCardsFromDueReviews() {
        UUID user = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-08T10:00:00Z");
        Instant due = now.minusSeconds(60);
        Instant future = now.plusSeconds(86400);
        insertNotebookCard(user, 1, 0, null, "ACTIVE", now);
        insertNotebookCard(user, 1, 2, due, "ACTIVE", now);
        insertNotebookCard(user, 2, 0, due, "ACTIVE", now);
        insertNotebookCard(user, 3, 1, future, "ACTIVE", now);
        insertNotebookCard(user, 4, 2, due, "ACTIVE", now);
        insertNotebookCard(user, 5, 0, future, "ACTIVE", now);
        insertNotebookCard(user, 3, 2, due, "DELETED", now);
        insertNotebookCard(UUID.randomUUID(), 1, 0, null, "ACTIVE", now);

        var summary = adapter.summarize(user, now, now.minusSeconds(36000), now.plusSeconds(50400));

        assertEquals(6, summary.total());
        assertEquals(1, summary.newCount());
        assertEquals(3, summary.inProgressCount());
        assertEquals(2, summary.mastered());
        assertEquals(summary.total(), summary.newCount() + summary.inProgressCount() + summary.mastered());
        assertEquals(5, summary.learnedCount());
        assertEquals(4, summary.dueNow());
        assertEquals(3, summary.dueReviewCount());

        var duePage = adapter.findEntries(user, new NotebookQuery(null, null, true, "DUE", 0, 1, null, null, true), now);
        assertEquals(3, duePage.total());
        assertEquals(1, duePage.items().size());
        assertTrue(duePage.items().stream().allMatch(card -> card.reviewCount() > 0 || card.leitnerBox() >= 2));
        var newPage = adapter.findEntries(user, new NotebookQuery(null, null, true, "DUE", 0, 50, null, null, false), now);
        assertEquals(1, newPage.total());
        assertEquals(0, newPage.items().getFirst().reviewCount());

        var empty = adapter.summarize(UUID.randomUUID(), now, now.minusSeconds(36000), now.plusSeconds(50400));
        assertEquals(0, empty.total());
        assertEquals(0, empty.newCount());
        assertEquals(0, empty.inProgressCount());
        assertEquals(0, empty.dueReviewCount());
    }

    private void insertNotebookCard(UUID user, int box, int reviews, Instant nextReview, String status, Instant now) {
        UUID item = UUID.randomUUID();
        UUID sense = UUID.randomUUID();
        String lemma = "overview-" + item;
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status) values(?,?,?,'ACTIVE')", item, lemma, lemma);
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status) values(?,?,'NOUN','nghĩa','Example.','ACTIVE')", sense, item);
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,source_reference_id,front,back,status,leitner_box,review_count,next_review_at,created_at) values(?,?,'VOCABULARY_SENSE',?,?,'word','meaning',?,?,?,?,?)",
                UUID.randomUUID(), user, sense, sense, status, box, reviews,
                nextReview == null ? null : java.sql.Timestamp.from(nextReview), java.sql.Timestamp.from(now));
    }

    @Test void catalogItemResolvesPreferredAudioKey() {
        UUID item = UUID.randomUUID();
        String key = "vocabulary/pronunciation/us/catalog-word.mp3";
        String url = "https://storage.example/storage/v1/object/public/media/" + key;
        when(objectStorage.publicUrl("media", key)).thenReturn(url);
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,audio_us_reference) values(?,?,?,'ACTIVE',?)",
                item, "catalog word", "catalog word", key);
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status) values(?,?,'NOUN','nghĩa','Example.','ACTIVE')",
                UUID.randomUUID(), item);

        assertEquals(url, catalogStore.findActiveItem(item).orElseThrow().pronunciationAudioReference());
    }

    @Test void catalogItemKeepsUkAudioSeparateFromPreferredAudio() {
        UUID usOnly = UUID.randomUUID();
        UUID legacyOnly = UUID.randomUUID();
        UUID ukAndUs = UUID.randomUUID();
        String usKey = "vocabulary/pronunciation/us/us-only.mp3";
        String ukKey = "vocabulary/pronunciation/uk/uk.mp3";
        String usOnlyUrl = "https://storage.example/storage/v1/object/public/media/" + usKey;
        String ukUrl = "https://storage.example/storage/v1/object/public/media/" + ukKey;
        String legacyUrl = "https://legacy.example/legacy.mp3";
        String usUrl = "https://storage.example/storage/v1/object/public/media/vocabulary/pronunciation/us/us.mp3";
        when(objectStorage.publicUrl("media", usKey)).thenReturn(usOnlyUrl);
        when(objectStorage.publicUrl("media", ukKey)).thenReturn(ukUrl);
        when(objectStorage.publicUrl("media", "vocabulary/pronunciation/us/us.mp3")).thenReturn(usUrl);
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,audio_us_reference) values(?,?,?,'ACTIVE',?)",
                usOnly, "us only", "us only", usKey);
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,pronunciation_audio_reference) values(?,?,?,'ACTIVE',?)",
                legacyOnly, "legacy only", "legacy only", legacyUrl);
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,audio_uk_reference,audio_us_reference) values(?,?,?,'ACTIVE',?,?)",
                ukAndUs, "uk and us", "uk and us", ukKey, "vocabulary/pronunciation/us/us.mp3");

        var usItem = catalogStore.findActiveItem(usOnly).orElseThrow();
        assertNull(usItem.audioUkReference());
        assertEquals(usOnlyUrl, usItem.audioUsReference());
        assertEquals(usOnlyUrl, usItem.pronunciationAudioReference());

        var legacyItem = catalogStore.findActiveItem(legacyOnly).orElseThrow();
        assertEquals(legacyUrl, legacyItem.audioUkReference());

        var ukUsItem = catalogStore.findActiveItem(ukAndUs).orElseThrow();
        assertEquals(ukUrl, ukUsItem.audioUkReference());
        assertEquals(usUrl, ukUsItem.audioUsReference());
        assertEquals(usUrl, ukUsItem.pronunciationAudioReference());
    }

    @Test void pronunciationAudioIsReturnedOnlyForWordsThatHaveAny() {
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status,audio_uk_reference) values(?,?,?,'ACTIVE',?)",
                UUID.randomUUID(), "audio probe", "audio probe", "https://cdn.example.com/probe.mp3");
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status) values(?,?,?,'ACTIVE')",
                UUID.randomUUID(), "silent probe", "silent probe");

        var audio = catalogStore.pronunciationAudio(List.of("audio probe", "silent probe", "unknown probe"));

        assertEquals(List.of("audio probe"), List.copyOf(audio.keySet()));
        assertEquals("https://cdn.example.com/probe.mp3", audio.get("audio probe").audioUk());
        assertNull(audio.get("audio probe").audioUs());
        assertTrue(catalogStore.pronunciationAudio(List.of()).isEmpty());
    }

    @Test void catalogBrowseFiltersVietnameseAndCefrAndReturnsEnrichedDetails() {
        UUID item=UUID.randomUUID(), sense=UUID.randomUUID(), topic=UUID.fromString("c1000000-0000-4000-8000-000000000002");
        jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status) values(?,?,?,'ACTIVE')",item,"test lemma","test lemma");
        jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,english_definition,example_sentence,status,cefr_level,topic_id) values(?,?,'NOUN',?,?,?,'ACTIVE','B2',?)",
                sense,item,"từ tìm kiếm","a test definition","A test example.",topic);
        jdbc.update("insert into vocabulary_collocations(sense_id,phrase,meaning_vi,example) values(?,?,?,?)",sense,"test phrase","cụm thử nghiệm","A test phrase.");
        jdbc.update("insert into vocabulary_relations(sense_id,related_lemma,kind) values(?,?,'SYNONYM')",sense,"sample");
        jdbc.update("insert into vocabulary_common_mistakes(sense_id,wrong_usage,correct_usage) values(?,?,?)",sense,"wrong form","correct form");
        jdbc.update("insert into vocabulary_examples(sense_id,sentence,translation_vi) values(?,?,?)",sense,"A separate example.","Một ví dụ riêng.");

        var filtered=catalog.browse(browse("từ tìm kiếm",true,CefrLevel.B2,topic,0));
        assertEquals(1L,filtered.total());
        var found=filtered.items().getFirst();
        assertEquals(item,found.id());
        assertEquals("test lemma",found.lemma());
        var enriched=found.senses().getFirst();
        assertEquals(sense,enriched.id());
        assertEquals(CefrLevel.B2,enriched.cefrLevel());
        assertEquals(5.5,enriched.bandRange().min());
        assertEquals(1,enriched.collocations().size());
        assertEquals(1,enriched.synonyms().size());
        assertEquals(1,enriched.commonMistakes().size());
        assertEquals(1,enriched.examples().size());
        assertEquals(1,enriched.counts().thesaurus());
        assertEquals(1,found.counts().definitions());
        assertEquals(0L,catalog.browse(browse("nothing",true,CefrLevel.B2,topic,0)).total());
    }

    @Test void searchTextIsMatchedLiterallyNotAsLikeWildcards() {
        long all=catalog.browse(browse("",false,null,null,0)).total();
        assertTrue(all>10);
        for (String wildcard : new String[] {"%","_","\\","a%","%_%"}) {
            assertEquals(0L,catalog.browse(browse(wildcard,false,null,null,0)).total(),wildcard);
            assertEquals(0L,catalog.browse(browse(wildcard,true,null,null,0)).total(),wildcard);
        }
        assertTrue(catalog.suggestions("%").isEmpty());
        assertTrue(catalog.suggestions("_").isEmpty());
        assertFalse(catalog.suggestions("pro").isEmpty());
    }

    @Test void mindmapDoesNotExceedEightyNodes() {
        UUID topic=UUID.fromString("c1000000-0000-4000-8000-000000000002");
        for(int i=0;i<45;i++) {
            UUID item=UUID.randomUUID(),sense=UUID.randomUUID();
            jdbc.update("insert into vocabulary_items(id,lemma,normalized_lemma,status) values(?,?,?,'ACTIVE')",item,"mapword"+i,"mapword"+i);
            jdbc.update("insert into vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status,topic_id) values(?,?,'NOUN',?,'Example.','ACTIVE',?)",sense,item,"nghĩa "+i,topic);
            jdbc.update("insert into vocabulary_collocations(sense_id,phrase) values(?,?)",sense,"phrase"+i);
            jdbc.update("insert into vocabulary_relations(sense_id,related_lemma,kind) values(?,?,'SYNONYM')",sense,"synonym"+i);
        }
        var map=catalog.mindmap(topic,null);
        assertEquals(80,map.nodes().size());
        assertTrue(map.edges().size()<=80);
    }

    @Test void listsTopicsAndPagesBandAndTopicSets() {
        assertEquals(7,catalog.topics().size());
        assertFalse(catalog.suggestions("re").isEmpty());
        var bands=catalog.sets(VocabularySetKind.BAND,new PageQuery(0,10));
        assertEquals(6L,bands.total());
        UUID bandId=UUID.fromString("c2000000-0000-4000-8000-000000000004");
        assertEquals(VocabularySetKind.BAND,catalog.set(bandId).kind());
        var bandWords=catalog.setWords(bandId,null,new PageQuery(0,10));
        assertTrue(bandWords.total()>0);
        UUID topicSet=UUID.fromString("c2000000-0000-4000-8000-000000000106");
        assertEquals(VocabularySetKind.TOPIC,catalog.set(topicSet).kind());
        var topicWords=catalog.setWords(topicSet,null,new PageQuery(0,10));
        assertTrue(topicWords.total()>0);
        UUID proficiencySet=UUID.fromString("c2000000-0000-4000-8000-000000000006");
        assertTrue(catalog.setWords(proficiencySet,null,new PageQuery(0,10)).total()>0);
        assertTrue(catalog.browse(browse("",false,null,null,1_000_000)).items().isEmpty());
        assertTrue(catalog.sets(VocabularySetKind.BAND,new PageQuery(1_000_000,10)).items().isEmpty());
    }

    private static CatalogBrowseQuery browse(String text,boolean vietnamese,CefrLevel cefr,UUID topic,int page) {
        return new CatalogBrowseQuery(text,vietnamese,cefr,topic,new PageQuery(page,10));
    }

    @Test void progressAggregatesAreScopedToTheCurrentUserAndRespectCatalogFilters() {
        UUID userA=UUID.randomUUID(),userB=UUID.randomUUID();
        UUID research= sense("research"), algorithm=sense("algorithm");
        Instant reviewedAt=Instant.parse("2026-10-27T07:00:00Z");
        UUID cardA=insertCard(userA,research,2,1,reviewedAt);
        UUID cardB=insertCard(userB,algorithm,4,1,reviewedAt);
        UUID session=UUID.randomUUID();
        jdbc.update("insert into flashcard_review_events(user_id,flashcard_id,vocabulary_sense_id,session_id,correct,reviewed_at) values(?,?,?,?,?,?)",
                userA,cardA,research,session,true,java.sql.Timestamp.from(reviewedAt));
        jdbc.update("insert into flashcard_review_events(user_id,flashcard_id,vocabulary_sense_id,session_id,correct,reviewed_at) values(?,?,?,?,?,?)",
                userB,cardB,algorithm,UUID.randomUUID(),false,java.sql.Timestamp.from(reviewedAt));

        assertEquals(120,progress.weeklyTarget(userA,120));
        Instant weekStart=Instant.parse("2026-10-25T17:00:00Z"),weekEnd=Instant.parse("2026-11-01T17:00:00Z");
        assertEquals(1,progress.weeklyProgress(userA,weekStart,weekEnd));
        assertEquals(List.of(java.time.LocalDate.of(2026,10,27)),progress.reviewDays(userA,
                java.time.LocalDate.of(2026,10,26),java.time.LocalDate.of(2026,11,2),java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        progress.saveWeeklyTarget(userA,80);
        assertEquals(80,progress.weeklyTarget(userA,120));

        var aMapDue=progress.vocabularyMap(userA,reviewedAt).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        var bMapDue=progress.vocabularyMap(userB,reviewedAt).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        assertEquals(1,aMapDue.get("B2").needsReview());
        assertEquals(0,aMapDue.get("B2").learned());
        assertEquals(1,bMapDue.get("C1").needsReview());

        Instant beforeDue=reviewedAt.minusSeconds(60);
        var aMap=progress.vocabularyMap(userA,beforeDue).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        var bMap=progress.vocabularyMap(userB,beforeDue).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        assertEquals(1,aMap.get("B2").learning());
        assertEquals(0,aMap.get("B2").learned());
        assertEquals(0,bMap.get("B2").learned());
        assertEquals(1,bMap.get("C1").learned());

        var filtered=adapter.findEntries(userA,new NotebookQuery(null,null,null,"RECENT",0,20,
                UUID.fromString("c1000000-0000-4000-8000-000000000001"),UUID.fromString("c2000000-0000-4000-8000-000000000004")),reviewedAt);
        assertEquals(1,filtered.total());
        assertEquals("B2",filtered.items().getFirst().cefrLevel());
        assertEquals("Education",filtered.items().getFirst().topicName());

        UUID educationSet=UUID.fromString("c2000000-0000-4000-8000-000000000101");
        var aTopics=progress.topicsProgress(userA,educationSet,reviewedAt);
        var bTopics=progress.topicsProgress(userB,educationSet,reviewedAt);
        assertEquals(1,aTopics.stream().filter(t->t.name().equals("Education")).findFirst().orElseThrow().learned());
        assertTrue(progress.nextWords(userA,aTopics.getFirst().topicId(),educationSet).size()<=5);
        assertEquals(0,bTopics.stream().filter(t->t.name().equals("Education")).findFirst().orElseThrow().learned());
        assertTrue(progress.setProgress(userA,UUID.fromString("c2000000-0000-4000-8000-000000000004"),reviewedAt).orElseThrow().learned()>0);
        assertEquals(session,progress.recentResult(userA).orElseThrow().sessionId());
        assertTrue(progress.recentResult(userB).isPresent());
        assertEquals(0,progress.achievementCounts(userA,reviewedAt).masteredWords());
    }

    @Test void vocabularyMapBucketsAreMutuallyExclusiveAndMatchReportScenario() {
        UUID user=UUID.randomUUID();
        UUID environment=sense("environment");
        UUID habitat=sense("habitat");
        UUID sustainable=sense("sustainable");
        Instant now=Instant.parse("2026-12-12T10:00:00Z");
        Instant future=now.plusSeconds(86400);
        Instant past=now.minusSeconds(3600);

        insertCardWithNextReview(user,environment,1,0,now,future);
        insertCardWithNextReview(user,habitat,1,0,now,future);
        insertCardWithNextReview(user,sustainable,3,1,now,future);

        var map=progress.vocabularyMap(user,now).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));

        var b1=map.get("B1");
        assertEquals(0,b1.learned());
        assertEquals(0,b1.learning());
        assertEquals(0,b1.needsReview());
        assertTrue(b1.total()>0);

        var b2=map.get("B2");
        assertEquals(0,b2.learned());
        assertEquals(1,b2.learning());
        assertEquals(0,b2.needsReview());
        long b2NotLearned=b2.total()-b2.learned()-b2.learning()-b2.needsReview();
        assertEquals(b2.total(),b2.learned()+b2.learning()+b2.needsReview()+b2NotLearned);

        // When environment becomes due, it moves into needsReview (not learned/learning)
        jdbc.update("update flashcards set next_review_at=? where user_id=? and vocabulary_sense_id=?",
                java.sql.Timestamp.from(past),user,environment);
        var mapDue=progress.vocabularyMap(user,now).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        assertEquals(1,mapDue.get("B1").needsReview());
        assertEquals(0,mapDue.get("B1").learned());
        assertEquals(0,mapDue.get("B1").learning());

        // A word just saved has no schedule yet; the notebook lists it as due now, so the map must too.
        jdbc.update("update flashcards set next_review_at=null where user_id=? and vocabulary_sense_id=?",user,habitat);
        var mapNew=progress.vocabularyMap(user,now).stream().collect(java.util.stream.Collectors.toMap(
                com.ieltspath.library.application.port.VocabularyProgressReader.BandCounts::cefr,x->x));
        assertEquals(1,mapNew.get("B2").needsReview());
        assertEquals(1,mapNew.get("B2").learning());
    }

    private UUID insertCardWithNextReview(UUID user,UUID sense,int box,int reviewCount,Instant createdAt,Instant nextReviewAt) {
        UUID card=UUID.randomUUID();
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,source_reference_id,front,back,status,leitner_box,created_at,next_review_at,last_reviewed_at,review_count) values(?,?,'VOCABULARY_SENSE',?,?,?,?,'ACTIVE',?,?,?,?,?)",
                card,user,sense,sense,"front","back",box,java.sql.Timestamp.from(createdAt),java.sql.Timestamp.from(nextReviewAt),
                reviewCount>0?java.sql.Timestamp.from(createdAt):null,reviewCount);
        return card;
    }

    private UUID sense(String lemma) {
        return jdbc.queryForObject("select s.id from vocabulary_senses s join vocabulary_items i on i.id=s.vocabulary_item_id where i.normalized_lemma=? and s.status='ACTIVE' order by s.sort_order limit 1",UUID.class,lemma);
    }

    private UUID insertCard(UUID user,UUID sense,int box,int reviewCount,Instant reviewedAt) {
        UUID card=UUID.randomUUID();
        jdbc.update("insert into flashcards(id,user_id,source_type,vocabulary_sense_id,source_reference_id,front,back,status,leitner_box,created_at,next_review_at,last_reviewed_at,review_count) values(?,?,'VOCABULARY_SENSE',?,?,?,?,'ACTIVE',?,?,?,?,?)",
                card,user,sense,sense,"front","back",box,java.sql.Timestamp.from(reviewedAt),java.sql.Timestamp.from(reviewedAt),java.sql.Timestamp.from(reviewedAt),reviewCount);
        return card;
    }
}
