package org.hk.flixly.repository;

import org.hk.flixly.model.entity.EditorialShelfItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EditorialShelfItemRepository extends JpaRepository<EditorialShelfItemEntity, Long> {
    List<EditorialShelfItemEntity> findByShelfIdOrderByPositionAsc(Long shelfId);

    void deleteByShelfId(Long shelfId);

    long countByShelfId(Long shelfId);
}
