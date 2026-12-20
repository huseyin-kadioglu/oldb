package org.hk.flixly.repository;

import org.hk.flixly.model.entity.EditorialShelfEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EditorialShelfRepository extends JpaRepository<EditorialShelfEntity, Long> {
    List<EditorialShelfEntity> findAllByOrderBySortOrderAscIdAsc();

    List<EditorialShelfEntity> findByStatusOrderBySortOrderAscIdAsc(String status);
}
