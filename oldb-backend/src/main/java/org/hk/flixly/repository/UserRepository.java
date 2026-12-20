package org.hk.flixly.repository;

import org.hk.flixly.model.UserEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends CrudRepository<UserEntity, Integer> {
    Optional<UserEntity> findByEmail(String email);

    Optional<UserEntity> findByEmailAndStatus(String email, boolean status);

    Optional<UserEntity> findByUsername(String username);

    Optional<UserEntity> findByAuthProviderAndProviderSubject(String authProvider, String providerSubject);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    Optional<UserEntity> findByActivationToken(String token);

    long countByStatusTrue();

    /**
     * Username + display name only — email is intentionally excluded from discovery search.
     */
    @Query(value = """
            SELECT * FROM users u
            WHERE u.status = TRUE
              AND (
                LOWER(u.username) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(u.full_name) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY
              CASE
                WHEN LOWER(u.username) = LOWER(:q) THEN 0
                WHEN LOWER(u.username) LIKE LOWER(CONCAT(:q, '%')) THEN 1
                WHEN LOWER(u.full_name) LIKE LOWER(CONCAT(:q, '%')) THEN 2
                ELSE 3
              END,
              u.username ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserEntity> searchByUsernameOrFullName(@Param("q") String q, @Param("limit") int limit);

    @Query(value = """
            SELECT u.* FROM users u
            LEFT JOIN user_follows f ON f.following_id = u.id
            WHERE u.status = TRUE
            GROUP BY u.id
            ORDER BY COUNT(f.id) DESC, u.username ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<UserEntity> findPopularByFollowers(@Param("limit") int limit);
}
