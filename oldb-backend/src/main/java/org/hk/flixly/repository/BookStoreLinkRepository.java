package org.hk.flixly.repository;

import org.hk.flixly.model.entity.BookStoreLinkEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookStoreLinkRepository extends JpaRepository<BookStoreLinkEntity, Long> {

    List<BookStoreLinkEntity> findByBookIdOrderByStoreCodeAsc(Long bookId);

    List<BookStoreLinkEntity> findByBookIdAndActiveTrueOrderByStoreCodeAsc(Long bookId);

    Optional<BookStoreLinkEntity> findByBookIdAndStoreCode(Long bookId, String storeCode);

    @Query("select count(distinct l.bookId) from BookStoreLinkEntity l where l.active = true")
    long countDistinctActiveBookIds();

    @Query("select l.bookId from BookStoreLinkEntity l where l.active = true and l.storeCode = :storeCode")
    List<Long> findActiveBookIdsByStoreCode(@Param("storeCode") String storeCode);
}
