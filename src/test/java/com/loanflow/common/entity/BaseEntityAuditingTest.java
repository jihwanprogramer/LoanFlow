package com.loanflow.common.entity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BaseEntityAuditingTest {

    @Autowired
    private TestAuditEntityRepository repository;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    @Test
    @Transactional
    @DisplayName("엔티티 저장 시 createdAt과 updatedAt이 자동으로 채워진다")
    void whenEntitySaved_thenAuditFieldsAreNotNull() {
        // given
        TestAuditEntity entity = new TestAuditEntity("audit-test");

        // when
        TestAuditEntity saved = repository.saveAndFlush(entity);

        // then
        assertThat(saved.getCreatedAt())
                .as("createdAt은 null이면 안 됩니다")
                .isNotNull();
        assertThat(saved.getUpdatedAt())
                .as("updatedAt은 null이면 안 됩니다")
                .isNotNull();
    }

    @Test
    @DisplayName("엔티티 수정 시 updatedAt은 갱신되고 createdAt은 변경되지 않는다")
    void whenEntityUpdated_thenUpdatedAtChangesButCreatedAtDoesNot() throws InterruptedException {
        // given — 저장 후 DB에서 재조회해 마이크로초로 잘린 기준값을 확보
        TestAuditEntity entity = new TestAuditEntity("original");
        Long savedId = repository.saveAndFlush(entity).getId();

        TestAuditEntity fromDb = repository.findById(savedId)
                .orElseThrow(() -> new AssertionError("저장된 엔티티를 찾을 수 없습니다. id=" + savedId));

        LocalDateTime createdAtBefore = fromDb.getCreatedAt();
        LocalDateTime updatedAtBefore = fromDb.getUpdatedAt();

        // 타임스탬프 해상도 차이를 보장하기 위해 짧게 대기
        Thread.sleep(100);

        // when
        fromDb.updateName("modified");
        repository.saveAndFlush(fromDb);

        // then — 1차 캐시를 우회해 DB에서 직접 재조회
        TestAuditEntity updated = repository.findById(savedId)
                .orElseThrow(() -> new AssertionError("수정된 엔티티를 찾을 수 없습니다. id=" + savedId));

        assertThat(updated.getCreatedAt())
                .as("createdAt은 최초 저장 값과 동일해야 합니다")
                .isEqualTo(createdAtBefore);

        assertThat(updated.getUpdatedAt())
                .as("updatedAt은 수정 후 이전 값보다 이후여야 합니다")
                .isAfter(updatedAtBefore);

        assertThat(updated.getName())
                .as("name은 수정된 값이어야 합니다")
                .isEqualTo("modified");
    }
}
