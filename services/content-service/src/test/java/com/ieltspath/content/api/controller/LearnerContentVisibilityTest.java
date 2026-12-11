package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.content.application.usecase.*;
import com.ieltspath.content.domain.aggregate.Course;
import com.ieltspath.content.domain.aggregate.Topic;
import com.ieltspath.content.domain.repository.CourseRepository;
import com.ieltspath.content.domain.repository.TopicRepository;
import com.ieltspath.content.domain.vo.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={CourseController.class, TopicController.class}, properties={
        "spring.cloud.config.enabled=false", "app.auth.internal-jwt-issuer=urn:code-base:api-gateway"})
@Import({CommonSecurityAutoConfiguration.class, ListCoursesUseCase.class, GetTopicTreeUseCase.class,
        GetTopicUseCase.class})
@WithMockUser(username="10000000-0000-0000-0000-000000000001", roles="CUSTOMER")
class LearnerContentVisibilityTest {
    private static final byte[] KEY = new byte[32];
    static { new SecureRandom().nextBytes(KEY); }
    @DynamicPropertySource static void security(DynamicPropertyRegistry properties) {
        properties.add("app.auth.internal-jwt-secret", () -> Base64.getEncoder().encodeToString(KEY));
    }
    @Autowired MockMvc mvc;
    @MockitoBean CourseRepository courses;
    @MockitoBean TopicRepository topics;
    @MockitoBean CodeSettingsUseCases codes;
    @MockitoBean UpdateCourseUseCase updateCourse;
    @MockitoBean DeleteCourseUseCase deleteCourse;
    @MockitoBean UpdateTopicUseCase updateTopic;
    @MockitoBean ReorderTopicsUseCase reorder;
    @MockitoBean MediaReferencePolicy media;

    @Test void customerUsesOnlyActiveCourseQuery() throws Exception {
        var course = new Course(UUID.randomUUID(), "OPEN", "Khóa đang mở", new BigDecimal("6.5"),
                ContentStatus.ACTIVE, null, null);
        when(courses.findActiveOrderByBandLevel()).thenReturn(List.of(course));
        mvc.perform(get("/api/content/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
        verify(courses, never()).findAllOrderByBandLevel();
    }

    @ParameterizedTest
    @ValueSource(strings={"/api/content/topics", "/api/content/admin/topics"})
    void customerUsesVisibleTreeQueryOnBothAliases(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(topics).findAllVisibleToLearners();
        verify(topics, never()).findAll();
    }

    @ParameterizedTest
    @ValueSource(strings={"/api/content/topics", "/api/content/admin/topics"})
    void customerCannotReadHiddenTopicByIdOnEitherAlias(String path) throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get(path + "/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy chủ đề"));
        verify(topics).findVisibleToLearnersById(id);
        verify(topics, never()).findById(id);
    }

    @Test
    @WithMockUser(username="10000000-0000-0000-0000-000000000002", roles={"CONTENT_AUTHOR", "CUSTOMER"})
    void authorRetainsDraftAccessEvenWithLearnerRole() throws Exception {
        var topic = new Topic(UUID.randomUUID(), null, "HIDDEN_TOPIC", "Chủ đề chưa mở", 1,
                ContentStatus.INACTIVE, BandRange.UNBOUNDED, Skill.READING, null, null);
        when(courses.findAllOrderByBandLevel()).thenReturn(List.of(new Course(UUID.randomUUID(),
                "HIDDEN_COURSE", "Khóa chưa mở", new BigDecimal("6.5"), ContentStatus.INACTIVE, null, null)));
        when(topics.findAll()).thenReturn(List.of(topic));
        when(topics.findById(topic.getId())).thenReturn(Optional.of(topic));
        mvc.perform(get("/api/content/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("INACTIVE"));
        mvc.perform(get("/api/content/topics")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("INACTIVE"));
        mvc.perform(get("/api/content/topics/" + topic.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        verify(courses, never()).findActiveOrderByBandLevel();
        verify(topics, never()).findAllVisibleToLearners();
    }
}
