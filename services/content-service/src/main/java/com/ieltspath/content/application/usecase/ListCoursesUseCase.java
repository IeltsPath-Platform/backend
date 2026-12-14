package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.result.CourseResult;
import com.ieltspath.content.domain.repository.CourseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ListCoursesUseCase {
    private final CourseRepository repository;

    public ListCoursesUseCase(CourseRepository repository) { this.repository = repository; }

    public List<CourseResult> execute() {
        return repository.findAllOrderByBandLevel().stream().map(CourseResult::from).toList();
    }

    public List<CourseResult> executeForLearner() {
        return repository.findActiveOrderByBandLevel().stream().map(CourseResult::from).toList();
    }
}
