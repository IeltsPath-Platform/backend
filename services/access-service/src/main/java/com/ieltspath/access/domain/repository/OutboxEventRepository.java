package com.ieltspath.access.domain.repository;

import com.ieltspath.access.domain.entity.OutboxEvent;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository {

    Optional<OutboxEvent> findById(UUID id);

    OutboxEvent save(OutboxEvent event);
}
