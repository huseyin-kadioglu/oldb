package org.hk.flixly.repository;

import org.hk.flixly.model.entity.CatalogImportRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CatalogImportRunRepository extends JpaRepository<CatalogImportRunEntity, Long> {

    List<CatalogImportRunEntity> findTop20ByOrderByCreatedAtDesc();
}
