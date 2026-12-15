package org.hk.flixly.repository;

import org.hk.flixly.model.entity.AppleAuthCredentialEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppleAuthCredentialRepository extends JpaRepository<AppleAuthCredentialEntity, UUID> {

    Optional<AppleAuthCredentialEntity> findByProviderSubject(String providerSubject);

    Optional<AppleAuthCredentialEntity> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}
