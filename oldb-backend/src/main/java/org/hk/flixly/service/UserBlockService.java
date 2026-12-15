package org.hk.flixly.service;

import org.hk.flixly.model.BlockedUserDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserBlockEntity;
import org.hk.flixly.repository.UserBlockRepository;
import org.hk.flixly.repository.UserFollowRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class UserBlockService {

    private final UserBlockRepository blockRepository;
    private final UserFollowRepository followRepository;
    private final UserRepository userRepository;

    public UserBlockService(
            UserBlockRepository blockRepository,
            UserFollowRepository followRepository,
            UserRepository userRepository) {
        this.blockRepository = blockRepository;
        this.followRepository = followRepository;
        this.userRepository = userRepository;
    }

    public boolean isBlockedEitherWay(Long a, Long b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        return blockRepository.existsBetween(a, b);
    }

    public Set<Long> blockedPairIds(Long viewerId) {
        if (viewerId == null) {
            return Set.of();
        }
        return new HashSet<>(blockRepository.findBlockedPairIds(viewerId));
    }

    @Transactional
    public void block(UserDetails principal, String username) {
        UserEntity blocker = requireUser(principal);
        UserEntity blocked = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
        if (blocker.getId().equals(blocked.getId())) {
            throw new IllegalArgumentException("Kendini engelleyemezsin");
        }
        if (blockRepository.existsByBlockerIdAndBlockedId(blocker.getId(), blocked.getId())) {
            return;
        }
        blockRepository.save(UserBlockEntity.builder()
                .blockerId(blocker.getId())
                .blockedId(blocked.getId())
                .build());
        // Drop mutual follows; unblock does not restore them.
        followRepository.deleteByFollowerIdAndFollowingId(blocker.getId(), blocked.getId());
        followRepository.deleteByFollowerIdAndFollowingId(blocked.getId(), blocker.getId());
    }

    @Transactional
    public void unblock(UserDetails principal, String username) {
        UserEntity blocker = requireUser(principal);
        UserEntity blocked = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
        blockRepository.deleteByBlockerIdAndBlockedId(blocker.getId(), blocked.getId());
    }

    @Transactional(readOnly = true)
    public List<BlockedUserDto> listBlocked(UserDetails principal) {
        UserEntity blocker = requireUser(principal);
        return blockRepository.findByBlockerIdOrderByCreatedAtDesc(blocker.getId()).stream()
                .map(row -> {
                    UserEntity u = userRepository.findById(row.getBlockedId().intValue()).orElse(null);
                    if (u == null) {
                        return null;
                    }
                    return BlockedUserDto.builder()
                            .userId(u.getId())
                            .username(u.getProfilName())
                            .profileName(u.getFullName() != null && !u.getFullName().isBlank()
                                    ? u.getFullName()
                                    : u.getProfilName())
                            .avatarUrl(u.getAvatarUrl())
                            .blockedAt(row.getCreatedAt())
                            .build();
                })
                .filter(dto -> dto != null)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isBlocking(UserDetails principal, String username) {
        UserEntity blocker = requireUser(principal);
        return userRepository.findByUsername(username)
                .map(u -> blockRepository.existsByBlockerIdAndBlockedId(blocker.getId(), u.getId()))
                .orElse(false);
    }

    private UserEntity requireUser(UserDetails userDetails) {
        if (userDetails == null) {
            throw new IllegalArgumentException("Giriş gerekli");
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
    }
}
