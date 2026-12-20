package org.hk.flixly.service;

import org.hk.flixly.model.UserDiscoveryDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserFollowEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserFollowRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class UserDiscoveryService {

    private static final List<String> READ_STATUSES = List.of(
            BookActivityStatus.READ,
            BookActivityStatus.COMPLETED
    );

    private final UserRepository userRepository;
    private final UserFollowRepository followRepository;
    private final UserBookMapRepository bookMapRepository;
    private final UserBlockService userBlockService;

    public UserDiscoveryService(
            UserRepository userRepository,
            UserFollowRepository followRepository,
            UserBookMapRepository bookMapRepository,
            UserBlockService userBlockService) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
        this.bookMapRepository = bookMapRepository;
        this.userBlockService = userBlockService;
    }

    @Transactional(readOnly = true)
    public List<UserDiscoveryDto> search(String rawQuery, Long viewerId, int limit) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (q.length() < 2) {
            return List.of();
        }
        // Never search email — username + display name only.
        int capped = Math.min(Math.max(limit, 1), 30);
        List<UserEntity> matches = userRepository.searchByUsernameOrFullName(q, capped * 3);
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        List<UserDiscoveryDto> result = new ArrayList<>();
        for (UserEntity user : matches) {
            if (viewerId != null && viewerId.equals(user.getId())) {
                continue;
            }
            if (blocked.contains(user.getId())) {
                continue;
            }
            if (!user.isStatus()) {
                continue;
            }
            result.add(toDto(user, viewerId));
            if (result.size() >= capped) {
                break;
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<UserDiscoveryDto> suggested(Long viewerId, int limit) {
        int capped = Math.min(Math.max(limit, 1), 30);
        List<UserEntity> matches = userRepository.findPopularByFollowers(capped * 3);
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        List<UserDiscoveryDto> result = new ArrayList<>();
        for (UserEntity user : matches) {
            if (viewerId != null && viewerId.equals(user.getId())) {
                continue;
            }
            if (blocked.contains(user.getId())) {
                continue;
            }
            if (!user.isStatus()) {
                continue;
            }
            UserDiscoveryDto dto = toDto(user, viewerId);
            if (dto.getFollowerCount() == null || dto.getFollowerCount() <= 0) {
                continue;
            }
            result.add(dto);
            if (result.size() >= capped) {
                break;
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<UserDiscoveryDto> followers(String username, Long viewerId, int limit) {
        UserEntity target = requireActiveUser(username);
        if (viewerId != null && userBlockService.isBlockedEitherWay(viewerId, target.getId())) {
            return List.of();
        }
        int capped = Math.min(Math.max(limit, 1), 100);
        List<UserFollowEntity> rows = followRepository.findByFollowingIdOrderByCreatedAtDesc(target.getId());
        return mapUserIds(rows.stream().map(UserFollowEntity::getFollowerId).toList(), viewerId, capped);
    }

    @Transactional(readOnly = true)
    public List<UserDiscoveryDto> following(String username, Long viewerId, int limit) {
        UserEntity target = requireActiveUser(username);
        if (viewerId != null && userBlockService.isBlockedEitherWay(viewerId, target.getId())) {
            return List.of();
        }
        int capped = Math.min(Math.max(limit, 1), 100);
        List<UserFollowEntity> rows = followRepository.findByFollowerIdOrderByCreatedAtDesc(target.getId());
        return mapUserIds(rows.stream().map(UserFollowEntity::getFollowingId).toList(), viewerId, capped);
    }

    @Transactional(readOnly = true)
    public List<UserDiscoveryDto> bookReaders(Long bookId, Long viewerId, int limit) {
        if (bookId == null) {
            return List.of();
        }
        int capped = Math.min(Math.max(limit, 1), 60);
        List<Long> userIds = bookMapRepository.findDistinctUserIdsByBookIdAndStatuses(bookId, READ_STATUSES);
        return mapUserIds(userIds, viewerId, capped);
    }

    private List<UserDiscoveryDto> mapUserIds(List<Long> userIds, Long viewerId, int limit) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        List<UserDiscoveryDto> result = new ArrayList<>();
        for (Long id : userIds) {
            if (id == null) {
                continue;
            }
            if (viewerId != null && viewerId.equals(id)) {
                continue;
            }
            if (blocked.contains(id)) {
                continue;
            }
            userRepository.findById(id.intValue()).ifPresent(user -> {
                if (!user.isStatus() || result.size() >= limit) {
                    return;
                }
                result.add(toDto(user, viewerId));
            });
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    private UserDiscoveryDto toDto(UserEntity user, Long viewerId) {
        String profileName = user.getFullName() != null && !user.getFullName().isBlank()
                ? user.getFullName()
                : user.getProfilName();
        Boolean following = viewerId == null
                ? null
                : followRepository.existsByFollowerIdAndFollowingId(viewerId, user.getId());
        return UserDiscoveryDto.builder()
                .userId(user.getId())
                .username(user.getProfilName())
                .profileName(profileName)
                .avatarUrl(user.getAvatarUrl())
                .following(following)
                .followerCount(followRepository.countByFollowingId(user.getId()))
                .build();
    }

    private UserEntity requireActiveUser(String username) {
        return userRepository.findByUsername(username)
                .filter(UserEntity::isStatus)
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
    }
}
