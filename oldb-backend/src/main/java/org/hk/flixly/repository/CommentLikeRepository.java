package org.hk.flixly.repository;

import org.hk.flixly.model.entity.CommentLikeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CommentLikeRepository extends JpaRepository<CommentLikeEntity, Long> {
    Optional<CommentLikeEntity> findByCommentIdAndUserId(Long commentId, Long userId);

    boolean existsByCommentIdAndUserId(Long commentId, Long userId);

    void deleteByCommentIdAndUserId(Long commentId, Long userId);

    void deleteByUserId(Long userId);

    void deleteByCommentId(Long commentId);

    void deleteByCommentIdIn(Collection<Long> commentIds);

    List<CommentLikeEntity> findByCommentIdInOrderByIdDesc(Collection<Long> commentIds);
}
