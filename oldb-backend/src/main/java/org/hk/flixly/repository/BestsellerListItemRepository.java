package org.hk.flixly.repository;

import org.hk.flixly.model.entity.BestsellerListItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BestsellerListItemRepository extends JpaRepository<BestsellerListItemEntity, Long> {

    List<BestsellerListItemEntity> findByListIdOrderByRankPositionAsc(Long listId);

    void deleteByListId(Long listId);

    long countByListId(Long listId);
}
