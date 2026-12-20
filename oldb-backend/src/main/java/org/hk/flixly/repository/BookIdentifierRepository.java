package org.hk.flixly.repository;

import org.hk.flixly.model.entity.BookIdentifierEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BookIdentifierRepository extends JpaRepository<BookIdentifierEntity, Long> {

    List<BookIdentifierEntity> findByBookId(Long bookId);

    Optional<BookIdentifierEntity> findByIdTypeAndIdValue(String idType, String idValue);

    List<BookIdentifierEntity> findByIdTypeAndIdValueIn(String idType, Iterable<String> values);

    void deleteByBookId(Long bookId);
}
