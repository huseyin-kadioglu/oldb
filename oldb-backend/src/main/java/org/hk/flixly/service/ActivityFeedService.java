package org.hk.flixly.service;

import org.hk.flixly.model.ActivityFeedItemDto;
import org.hk.flixly.model.FeaturedBookDto;
import org.hk.flixly.model.GroupedActivityDto;
import org.hk.flixly.model.GroupedActivityPageDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.UserBookMapEntity;
import org.hk.flixly.model.entity.CommentEntity;
import org.hk.flixly.model.entity.CommentLikeEntity;
import org.hk.flixly.model.entity.UserActivityEntity;
import org.hk.flixly.model.entity.UserFollowEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CommentLikeRepository;
import org.hk.flixly.repository.CommentRepository;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserFollowRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ActivityFeedService {

    private final ActivityRepository activityRepository;
    private final UserFollowRepository followRepository;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final UserBookMapRepository userBookMapRepository;
    private final NotificationService notificationService;
    private final UserBlockService userBlockService;

    public ActivityFeedService(
            ActivityRepository activityRepository,
            UserFollowRepository followRepository,
            UserRepository userRepository,
            BookRepository bookRepository,
            CommentRepository commentRepository,
            CommentLikeRepository commentLikeRepository,
            UserBookMapRepository userBookMapRepository,
            NotificationService notificationService,
            UserBlockService userBlockService) {
        this.activityRepository = activityRepository;
        this.followRepository = followRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
        this.commentRepository = commentRepository;
        this.commentLikeRepository = commentLikeRepository;
        this.userBookMapRepository = userBookMapRepository;
        this.notificationService = notificationService;
        this.userBlockService = userBlockService;
    }

    public List<ActivityFeedItemDto> feed(Long viewerId, String scope, int limit) {
        int lim = Math.min(Math.max(limit, 1), 80);
        String s = scope == null ? "friends" : scope.toLowerCase(Locale.ROOT);
        return switch (s) {
            case "you" -> viewerId == null ? List.of() : youFeed(viewerId, lim);
            case "incoming" -> viewerId == null ? List.of() : incomingFeed(viewerId, lim);
            case "community" -> communityFeed(lim);
            default -> viewerId == null ? communityFeed(lim) : friendsFeed(viewerId, lim);
        };
    }

    /** Ana sayfa: son topluluk aktiviteleri */
    public List<ActivityFeedItemDto> recentCommunity(int limit) {
        return communityFeed(Math.min(Math.max(limit, 1), 24));
    }

    private List<ActivityFeedItemDto> friendsFeed(Long viewerId, int limit) {
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        List<Long> following = followRepository.findFollowingIds(viewerId).stream()
                .filter(id -> !blocked.contains(id))
                .toList();
        if (following.isEmpty()) {
            // henüz kimseyi takip etmiyorsa topluluk akışını göster
            return filterBlocked(communityFeed(limit), viewerId);
        }
        return filterBlocked(
                mapActivities(activityRepository.findRecentByUserIds(following, limit), "friends"),
                viewerId);
    }

    private List<ActivityFeedItemDto> youFeed(Long viewerId, int limit) {
        return mapActivities(activityRepository.findRecentByUserIds(List.of(viewerId), limit), "you");
    }

    private List<ActivityFeedItemDto> communityFeed(int limit) {
        return mapActivities(activityRepository.findRecentAll(limit), "community");
    }

    private List<ActivityFeedItemDto> filterBlocked(List<ActivityFeedItemDto> items, Long viewerId) {
        if (viewerId == null || items == null || items.isEmpty()) {
            return items == null ? List.of() : items;
        }
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        if (blocked.isEmpty()) {
            return items;
        }
        return items.stream()
                .filter(item -> item.getUserId() == null || !blocked.contains(item.getUserId()))
                .toList();
    }

    private List<ActivityFeedItemDto> incomingFeed(Long viewerId, int limit) {
        List<ActivityFeedItemDto> items = new ArrayList<>();

        // Seni takip edenler
        Set<Long> blockedIncoming = userBlockService.blockedPairIds(viewerId);
        for (UserFollowEntity f : followRepository.findByFollowingIdOrderByCreatedAtDesc(viewerId)) {
            if (items.size() >= limit) break;
            if (blockedIncoming.contains(f.getFollowerId())) continue;
            UserEntity follower = userRepository.findById(f.getFollowerId().intValue()).orElse(null);
            if (follower == null) continue;
            items.add(ActivityFeedItemDto.builder()
                    .userId(follower.getId())
                    .username(follower.getProfilName())
                    .profileName(follower.getProfilName())
                    .avatarUrl(follower.getAvatarUrl())
                    .role(follower.getRole())
                    .status("FOLLOW")
                    .scope("incoming")
                    .incomingType("FOLLOW")
                    .createdAt(f.getCreatedAt())
                    .build());
        }

        // Yorumlarına gelen beğeniler
        List<CommentEntity> myComments = commentRepository.findByUserIdOrderByCreatedAtDesc(viewerId);
        Set<Long> commentIds = myComments.stream().map(CommentEntity::getId).collect(Collectors.toSet());
        if (!commentIds.isEmpty()) {
            Map<Long, CommentEntity> commentMap = myComments.stream()
                    .collect(Collectors.toMap(CommentEntity::getId, Function.identity(), (a, b) -> a));
            List<CommentLikeEntity> likes = commentLikeRepository.findByCommentIdInOrderByIdDesc(commentIds);
            for (CommentLikeEntity like : likes) {
                if (items.size() >= limit) break;
                if (like.getUserId().equals(viewerId)) continue;
                if (blockedIncoming.contains(like.getUserId())) continue;
                CommentEntity comment = commentMap.get(like.getCommentId());
                UserEntity liker = userRepository.findById(like.getUserId().intValue()).orElse(null);
                if (liker == null || comment == null) continue;
                items.add(ActivityFeedItemDto.builder()
                        .userId(liker.getId())
                        .username(liker.getProfilName())
                        .profileName(liker.getProfilName())
                        .avatarUrl(liker.getAvatarUrl())
                        .role(liker.getRole())
                        .bookId("BOOK".equals(comment.getTargetType()) ? comment.getTargetId() : null)
                        .comment(comment.getBody())
                        .status("COMMENT_LIKE")
                        .scope("incoming")
                        .incomingType("COMMENT_LIKE")
                        .build());
            }
        }

        return items.stream().limit(limit).toList();
    }

    private List<ActivityFeedItemDto> mapActivities(List<UserActivityEntity> activities, String scope) {
        if (activities == null || activities.isEmpty()) return List.of();

        Set<Long> userIds = activities.stream().map(UserActivityEntity::getUserId).collect(Collectors.toSet());
        Set<Long> bookIds = activities.stream().map(UserActivityEntity::getBookId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, UserEntity> users = new HashMap<>();
        for (Long id : userIds) {
            userRepository.findById(id.intValue()).ifPresent(u -> users.put(u.getId(), u));
        }
        Map<Long, BookEntity> books = bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(BookEntity::getId, Function.identity(), (a, b) -> a));

        Map<Long, Long> likeCounts = new HashMap<>();
        if (!bookIds.isEmpty()) {
            for (Object[] row : userBookMapRepository.countByBookIdsAndStatus(bookIds, BookActivityStatus.LIKE)) {
                likeCounts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        List<ActivityFeedItemDto> result = new ArrayList<>();
        for (UserActivityEntity a : activities) {
            UserEntity user = users.get(a.getUserId());
            BookEntity book = a.getBookId() != null ? books.get(a.getBookId()) : null;
            boolean hasReview = a.getComment() != null && !a.getComment().isBlank();
            result.add(ActivityFeedItemDto.builder()
                    .activityId(a.getId())
                    .userId(a.getUserId())
                    .username(user != null ? user.getProfilName() : null)
                    .profileName(user != null ? user.getProfilName() : null)
                    .avatarUrl(user != null ? user.getAvatarUrl() : null)
                    .role(user != null ? user.getRole() : null)
                    .bookId(a.getBookId())
                    .bookTitle(book != null ? book.getTitle() : null)
                    .coverUrl(book != null ? book.getCoverUrl() : null)
                    .publicationYear(book != null && book.getPublicationYear() > 0 ? book.getPublicationYear() : null)
                    .status(a.getStatus())
                    .rating(a.getRating())
                    .comment(a.getComment())
                    .hasReview(hasReview)
                    .likeCount(a.getBookId() != null ? likeCounts.getOrDefault(a.getBookId(), 0L) : 0L)
                    .readDate(a.getReadDate())
                    .updateDate(a.getUpdateDate())
                    .scope(scope)
                    .build());
        }
        return result;
    }

    /**
     * Takip edilen kişilerin son 7 günü. Aynı kullanıcı ve aynı gün içindeki
     * raf hareketleri tek satırda, aynı kitaba ait bitirme, puan ve yorum
     * tek kartta birleşir. Takip ilişkisi gizlilik sınırıdır; e-posta dönülmez.
     */
    public GroupedActivityPageDto followingGrouped(Long viewerId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 30);
        if (viewerId == null) {
            return GroupedActivityPageDto.builder()
                    .items(List.of()).page(safePage).size(safeSize).hasMore(false).followingAnyone(false)
                    .build();
        }
        Set<Long> blocked = userBlockService.blockedPairIds(viewerId);
        List<Long> following = followRepository.findFollowingIds(viewerId).stream()
                .filter(id -> !blocked.contains(id))
                .toList();
        if (following.isEmpty()) {
            return GroupedActivityPageDto.builder()
                    .items(List.of()).page(safePage).size(safeSize).hasMore(false).followingAnyone(false)
                    .build();
        }

        LocalDate cutoff = LocalDate.now().minusDays(6);
        List<RawEvent> events = new ArrayList<>();
        for (UserBookMapEntity map : userBookMapRepository.findRecentShelfMaps(following, 300)) {
            if (map.getBookId() == null || map.getUserId() == null || map.getUpdatedAt() == null) {
                continue;
            }
            if (BookActivityStatus.LIKE.equals(map.getStatus())) {
                events.add(RawEvent.shelf(map.getUserId(), map.getUpdatedAt().toLocalDate(), "LIKE", map.getBookId(), map.getUpdatedAt()));
            } else if (BookActivityStatus.LIBRARY.equals(map.getStatus())) {
                events.add(RawEvent.shelf(map.getUserId(), map.getUpdatedAt().toLocalDate(), "LIBRARY", map.getBookId(), map.getUpdatedAt()));
            } else if (BookActivityStatus.READLIST.equals(map.getStatus()) && map.getCurrentPage() != null && map.getCurrentPage() > 0) {
                LocalDate day = map.getReadingStartedAt() != null ? map.getReadingStartedAt() : map.getUpdatedAt().toLocalDate();
                LocalDateTime at = map.getReadingStartedAt() != null
                        ? map.getReadingStartedAt().atStartOfDay()
                        : map.getUpdatedAt();
                events.add(RawEvent.shelf(map.getUserId(), day, "STARTED", map.getBookId(), at));
            }
        }
        for (UserActivityEntity activity : activityRepository.findRecentByUserIds(following, 300)) {
            if (activity.getBookId() == null || activity.getUserId() == null) {
                continue;
            }
            boolean finished = activity.getReadDate() != null
                    && (BookActivityStatus.READ.equals(activity.getStatus())
                    || BookActivityStatus.COMPLETED.equals(activity.getStatus()));
            if (finished) {
                events.add(RawEvent.review(
                        activity.getUserId(),
                        activity.getReadDate(),
                        "FINISHED",
                        activity.getBookId(),
                        activity.getReadDate().atTime(LocalTime.NOON),
                        null,
                        null,
                        false
                ));
            }
            LocalDate ratedDay = activity.getUpdateDate() != null ? activity.getUpdateDate() : activity.getReadDate();
            if (activity.getRating() > 0 && ratedDay != null) {
                events.add(RawEvent.review(
                        activity.getUserId(), ratedDay, "RATED", activity.getBookId(), ratedDay.atTime(LocalTime.NOON),
                        activity.getRating(), null, false
                ));
            }
            if (activity.getComment() != null && !activity.getComment().isBlank() && ratedDay != null) {
                events.add(RawEvent.review(
                        activity.getUserId(), ratedDay, "COMMENTED", activity.getBookId(), ratedDay.atTime(LocalTime.NOON),
                        activity.getRating() > 0 ? activity.getRating() : null,
                        activity.getComment().trim(),
                        false
                ));
            }
        }
        for (CommentEntity comment : commentRepository.findRecentBookComments(following, 300)) {
            if (comment.getCreatedAt() == null || comment.getTargetId() == null || comment.getUserId() == null) {
                continue;
            }
            if (comment.getBody() == null || comment.getBody().isBlank()) {
                continue;
            }
            events.add(RawEvent.review(
                    comment.getUserId(),
                    comment.getCreatedAt().toLocalDate(),
                    "COMMENTED",
                    comment.getTargetId(),
                    comment.getCreatedAt(),
                    null,
                    comment.getBody().trim(),
                    comment.isSpoiler()
            ));
        }
        events.removeIf(event -> event.day() == null || event.day().isBefore(cutoff));

        Map<String, List<RawEvent>> grouped = new LinkedHashMap<>();
        for (RawEvent event : events) {
            String key = event.review()
                    ? event.userId() + ":" + event.day() + ":BOOK:" + event.bookId()
                    : event.userId() + ":" + event.day() + ":" + event.type();
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(event);
        }
        List<Map.Entry<String, List<RawEvent>>> ordered = new ArrayList<>(grouped.entrySet());
        ordered.sort((a, b) -> latest(b.getValue()).compareTo(latest(a.getValue())));

        int from = safePage * safeSize;
        if (from >= ordered.size()) {
            return GroupedActivityPageDto.builder()
                    .items(List.of()).page(safePage).size(safeSize).hasMore(false).followingAnyone(true)
                    .build();
        }
        int to = Math.min(from + safeSize, ordered.size());
        List<Map.Entry<String, List<RawEvent>>> slice = ordered.subList(from, to);

        Set<Long> userIds = new HashSet<>();
        Set<Long> bookIds = new HashSet<>();
        for (Map.Entry<String, List<RawEvent>> entry : slice) {
            for (RawEvent event : entry.getValue()) {
                userIds.add(event.userId());
                bookIds.add(event.bookId());
            }
        }
        Map<Long, UserEntity> users = new HashMap<>();
        for (Long id : userIds) {
            userRepository.findById(id.intValue()).ifPresent(user -> users.put(user.getId(), user));
        }
        Map<Long, BookEntity> books = bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(BookEntity::getId, Function.identity(), (a, b) -> a));

        List<GroupedActivityDto> items = new ArrayList<>();
        for (Map.Entry<String, List<RawEvent>> entry : slice) {
            List<RawEvent> rows = entry.getValue();
            RawEvent first = rows.get(0);
            UserEntity user = users.get(first.userId());
            LinkedHashMap<Long, FeaturedBookDto> uniqueBooks = new LinkedHashMap<>();
            for (RawEvent event : rows) {
                BookEntity book = books.get(event.bookId());
                if (book == null || uniqueBooks.containsKey(book.getId())) {
                    continue;
                }
                uniqueBooks.put(book.getId(), FeaturedBookDto.builder()
                        .id(book.getId())
                        .title(book.getTitle())
                        .coverUrl(book.getCoverUrl())
                        .build());
            }
            if (uniqueBooks.isEmpty() || user == null) {
                continue;
            }
            Double rating = null;
            String comment = null;
            boolean spoiler = false;
            boolean finished = false;
            boolean rated = false;
            boolean commented = false;
            for (RawEvent event : rows) {
                if ("FINISHED".equals(event.type())) finished = true;
                if ("RATED".equals(event.type())) rated = true;
                if ("COMMENTED".equals(event.type())) commented = true;
                if (event.rating() != null && event.rating() > 0) rating = event.rating();
                if (event.comment() != null && !event.comment().isBlank()) {
                    comment = event.comment();
                    spoiler = event.spoiler();
                }
            }
            String type = first.type();
            if (first.review()) {
                type = commented ? "COMMENTED" : rated ? "RATED" : finished ? "FINISHED" : first.type();
            }
            items.add(GroupedActivityDto.builder()
                    .id(entry.getKey())
                    .userId(user.getId())
                    .username(user.getProfilName())
                    .avatarUrl(user.getAvatarUrl())
                    .type(type)
                    .occurredAt(latest(rows))
                    .bookCount(uniqueBooks.size())
                    .books(new ArrayList<>(uniqueBooks.values()))
                    .rating(rating)
                    .comment(comment)
                    .spoiler(spoiler)
                    .build());
        }
        return GroupedActivityPageDto.builder()
                .items(items)
                .page(safePage)
                .size(safeSize)
                .hasMore(to < ordered.size())
                .followingAnyone(true)
                .build();
    }

    private static LocalDateTime latest(List<RawEvent> rows) {
        LocalDateTime best = LocalDateTime.MIN;
        for (RawEvent event : rows) {
            if (event.at() != null && event.at().isAfter(best)) {
                best = event.at();
            }
        }
        return best;
    }

    private record RawEvent(
            Long userId,
            LocalDate day,
            String type,
            Long bookId,
            LocalDateTime at,
            Double rating,
            String comment,
            boolean spoiler,
            boolean review
    ) {
        static RawEvent shelf(Long userId, LocalDate day, String type, Long bookId, LocalDateTime at) {
            return new RawEvent(userId, day, type, bookId, at, null, null, false, false);
        }

        static RawEvent review(
                Long userId,
                LocalDate day,
                String type,
                Long bookId,
                LocalDateTime at,
                Double rating,
                String comment,
                boolean spoiler
        ) {
            return new RawEvent(userId, day, type, bookId, at, rating, comment, spoiler, true);
        }
    }

    @Transactional
    public void follow(Long followerId, Long followingId) {
        if (followerId.equals(followingId)) {
            throw new IllegalArgumentException("Kendini takip edemezsin");
        }
        if (!userRepository.findById(followingId.intValue()).isPresent()) {
            throw new IllegalArgumentException("Kullanıcı bulunamadı");
        }
        if (userBlockService.isBlockedEitherWay(followerId, followingId)) {
            throw new IllegalArgumentException("Engellenen kullanıcıyı takip edemezsin");
        }
        if (followRepository.existsByFollowerIdAndFollowingId(followerId, followingId)) {
            return;
        }
        followRepository.save(UserFollowEntity.builder()
                .followerId(followerId)
                .followingId(followingId)
                .build());
        notificationService.notifyFollow(followerId, followingId);
    }

    @Transactional
    public void unfollow(Long followerId, Long followingId) {
        followRepository.deleteByFollowerIdAndFollowingId(followerId, followingId);
    }

    public boolean isFollowing(Long followerId, Long followingId) {
        return followRepository.existsByFollowerIdAndFollowingId(followerId, followingId);
    }

    public Map<String, Object> followStats(Long userId, Long viewerId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("followingCount", followRepository.countByFollowerId(userId));
        map.put("followerCount", followRepository.countByFollowingId(userId));
        map.put("following", viewerId != null && followRepository.existsByFollowerIdAndFollowingId(viewerId, userId));
        return map;
    }
}
