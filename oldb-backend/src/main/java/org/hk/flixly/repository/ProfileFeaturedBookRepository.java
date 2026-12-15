package org.hk.flixly.repository;

import org.hk.flixly.model.entity.ProfileFeaturedBookEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProfileFeaturedBookRepository extends JpaRepository<ProfileFeaturedBookEntity, Long> {
    List<ProfileFeaturedBookEntity> findByUserIdOrderByPositionAscIdAsc(Long userId);

    void deleteByUserId(Long userId);
}
