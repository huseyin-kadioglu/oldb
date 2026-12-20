package org.hk.flixly.service;

import org.hk.flixly.model.ActivityDto;
import org.hk.flixly.model.ShoppingBulkRequest;
import org.hk.flixly.model.ShoppingBulkResultDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserActivityEntity;
import org.hk.flixly.model.entity.UserBookMapEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
public class UserActivityService {

    public static final String OP_TRANSFER_TO_LIBRARY = "TRANSFER_TO_LIBRARY";
    public static final String OP_REMOVE_FROM_SHOPPING = "REMOVE_FROM_SHOPPING";


    private final ActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final UserBookMapRepository userBookMapRepository;
    private final NotificationService notificationService;
    private final GamificationService gamificationService;

    public UserActivityService(
            ActivityRepository activityRepository,
            UserRepository userRepository,
            UserBookMapRepository userBookMapRepository,
            NotificationService notificationService,
            GamificationService gamificationService) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.userBookMapRepository = userBookMapRepository;
        this.notificationService = notificationService;
        this.gamificationService = gamificationService;
    }

    public UserActivityEntity createActivity(ActivityDto activityDto, UserDetails userDetails) {
        UserEntity user = getUserEntity(userDetails);
        Long userId = user.getId();
        Long bookId = activityDto.getBookId();
        String status = activityDto.getStatus();

        // Exclusive temizlemeden önce oku — READLIST silinince readingStartedAt kaybolur
        LocalDate readingStartedAt = userBookMapRepository
                .findByUserIdAndBookIdAndStatus(userId, bookId, BookActivityStatus.READLIST)
                .map(UserBookMapEntity::getReadingStartedAt)
                .orElse(null);

        resolveStatusConflicts(userId, bookId, status);

        Optional<UserActivityEntity> existingActivity =
                activityRepository.findByUserIdAndBookIdAndStatus(userId, bookId, status);
        boolean fresh = existingActivity.isEmpty();
        boolean alreadyFinished = existingActivity.map(item -> item.getReadDate() != null).orElse(false);

        UserActivityEntity entity = existingActivity.orElseGet(UserActivityEntity::new);
        entity.setUserId(userId);
        entity.setBookId(bookId);
        if (fresh || activityDto.getRating() > 0) {
            entity.setRating(activityDto.getRating());
        }
        if (fresh || activityDto.getComment() != null) {
            entity.setComment(activityDto.getComment());
        }
        if (fresh || activityDto.getStartDate() != null) {
            entity.setStartDate(activityDto.getStartDate());
        }
        if (fresh || activityDto.getReadDate() != null) {
            entity.setReadDate(activityDto.getReadDate());
        }
        entity.setStatus(status);
        entity.setUpdateDate(LocalDate.now());

        // Tarihli bitirme: start boşsa progress başlangıcını kullan; tarihsiz READ'e dokunma
        if (isFinishedRead(status) && entity.getReadDate() != null) {
            if (entity.getStartDate() == null && readingStartedAt != null) {
                entity.setStartDate(readingStartedAt);
            }
            if (entity.getStartDate() != null && entity.getStartDate().isAfter(entity.getReadDate())) {
                entity.setStartDate(entity.getReadDate());
            }
        }

        activityRepository.save(entity);

        Optional<UserBookMapEntity> existingMap =
                userBookMapRepository.findByUserIdAndBookIdAndStatus(userId, bookId, status);

        UserBookMapEntity map = existingMap.orElseGet(UserBookMapEntity::new);
        map.setUserId(userId);
        map.setBookId(bookId);
        map.setStatus(status);
        if (BookActivityStatus.LIBRARY.equals(status) && activityDto.getLibraryFormat() != null) {
            map.setLibraryFormat(activityDto.getLibraryFormat());
        }
        if (activityDto.getCurrentPage() != null) {
            map.setCurrentPage(activityDto.getCurrentPage());
        }
        if (BookActivityStatus.READLIST.equals(status)) {
            applyCurrentlyReadingFlag(map, activityDto);
        }
        userBookMapRepository.save(map);

        if (isFinishedRead(status) && !alreadyFinished) {
            notificationService.notifySameBookReaders(userId, bookId);
        }

        gamificationService.evaluateAndPersist(userId);

        return entity;
    }

    private static boolean isFinishedRead(String status) {
        return BookActivityStatus.READ.equals(status) || BookActivityStatus.COMPLETED.equals(status);
    }

    /**
     * Okuyacağım vs Şu an okuyorum — aynı READLIST status; readingStartedAt ile ayrılır (schema migration yok).
     */
    private static void applyCurrentlyReadingFlag(UserBookMapEntity map, ActivityDto activityDto) {
        Boolean flag = activityDto.getCurrentlyReading();
        if (Boolean.TRUE.equals(flag)) {
            if (map.getReadingStartedAt() == null) {
                map.setReadingStartedAt(LocalDate.now());
            }
            return;
        }
        if (Boolean.FALSE.equals(flag)) {
            map.setReadingStartedAt(null);
            if (activityDto.getCurrentPage() == null) {
                map.setCurrentPage(null);
            }
            return;
        }
        // Legacy: sayfa ilerlemesi varsa started işaretle
        if (activityDto.getCurrentPage() != null
                && activityDto.getCurrentPage() > 0
                && map.getReadingStartedAt() == null) {
            map.setReadingStartedAt(LocalDate.now());
        }
    }

    public UserActivityEntity createActivityFromGhostMenu(ActivityDto activityDto, UserDetails userDetails) {
        UserEntity user = getUserEntity(userDetails);
        Long userId = user.getId();
        Long bookId = activityDto.getBookId();
        String actionType = activityDto.getActionType();

        Optional<UserBookMapEntity> mapEntity = userBookMapRepository.findByUserIdAndBookIdAndStatus(userId, bookId, actionType);
        if (mapEntity.isPresent()) {
            UserActivityEntity removed = removeActivity(mapEntity.get());
            return removed != null ? removed : stubActivity(userId, bookId, actionType);
        }

        resolveStatusConflicts(userId, bookId, actionType);
        return addActivity(userId, bookId, actionType, activityDto.getLibraryFormat());
    }

    private static UserActivityEntity stubActivity(Long userId, Long bookId, String status) {
        UserActivityEntity stub = new UserActivityEntity();
        stub.setUserId(userId);
        stub.setBookId(bookId);
        stub.setStatus(status);
        stub.setUpdateDate(LocalDate.now());
        return stub;
    }

    /**
     * Okuma durumu (READ/READLIST/DROPPED) birbirini dışlar.
     * Okunan kitap kütüphanede kalabilir; bırakılan kitap okunmuş veya kütüphanede olamaz.
     */
    private void resolveStatusConflicts(Long userId, Long bookId, String newStatus) {
        if (BookActivityStatus.isExclusiveReading(newStatus)) {
            for (String exclusive : BookActivityStatus.EXCLUSIVE_READING) {
                if (!exclusive.equals(newStatus)) {
                    removeStatusIfExists(userId, bookId, exclusive);
                }
            }
            if (BookActivityStatus.DROPPED.equals(newStatus)) {
                removeStatusIfExists(userId, bookId, BookActivityStatus.LIBRARY);
            }
        } else if (BookActivityStatus.LIBRARY.equals(newStatus)) {
            removeStatusIfExists(userId, bookId, BookActivityStatus.DROPPED);
        }
    }

    private void removeStatusIfExists(Long userId, Long bookId, String status) {
        userBookMapRepository.findByUserIdAndBookIdAndStatus(userId, bookId, status)
                .ifPresent(this::removeActivity);
    }

    private UserActivityEntity addActivity(Long userId, Long bookId, String status, String libraryFormat) {
        UserActivityEntity activity = new UserActivityEntity();
        activity.setUserId(userId);
        activity.setBookId(bookId);
        activity.setStatus(status);
        activity.setUpdateDate(LocalDate.now());
        activityRepository.save(activity);

        UserBookMapEntity map = new UserBookMapEntity();
        map.setUserId(userId);
        map.setBookId(bookId);
        map.setStatus(status);
        if (BookActivityStatus.LIBRARY.equals(status) && libraryFormat != null) {
            map.setLibraryFormat(libraryFormat);
        }
        userBookMapRepository.save(map);

        if (BookActivityStatus.READ.equals(status) || BookActivityStatus.COMPLETED.equals(status)) {
            notificationService.notifySameBookReaders(userId, bookId);
        }

        gamificationService.evaluateAndPersist(userId);

        return activity;
    }

    private UserActivityEntity removeActivity(UserBookMapEntity entity) {
        Optional<UserActivityEntity> existingActivity = activityRepository.findByUserIdAndBookIdAndStatus(
                entity.getUserId(), entity.getBookId(), entity.getStatus());

        existingActivity.ifPresent(activityRepository::delete);
        userBookMapRepository.delete(entity);

        return existingActivity.orElse(null);
    }

    private UserEntity getUserEntity(UserDetails userDetails) {
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("Kullanıcı bulunamadı: " + userDetails.getUsername()));
    }

    /**
     * Alınacaklar toplu işlemleri — tek transaction, idempotent.
     * TRANSFER_TO_LIBRARY: LIBRARY ekler (yoksa), SHOPPING kaldırır; READ/rating/yorum/tarih dokunulmaz.
     * REMOVE_FROM_SHOPPING: yalnızca SHOPPING kaldırır.
     */
    @Transactional
    public ShoppingBulkResultDto bulkShopping(ShoppingBulkRequest request, UserDetails userDetails) {
        UserEntity user = getUserEntity(userDetails);
        Long userId = user.getId();
        String operation = request.getOperation() == null
                ? ""
                : request.getOperation().trim().toUpperCase(Locale.ROOT);

        if (!OP_TRANSFER_TO_LIBRARY.equals(operation) && !OP_REMOVE_FROM_SHOPPING.equals(operation)) {
            throw new IllegalArgumentException(
                    "operation TRANSFER_TO_LIBRARY veya REMOVE_FROM_SHOPPING olmalı.");
        }

        Set<Long> bookIds = new LinkedHashSet<>();
        if (request.getBookIds() != null) {
            for (Long id : request.getBookIds()) {
                if (id != null && id > 0) {
                    bookIds.add(id);
                }
            }
        }

        List<Long> transferred = new ArrayList<>();
        List<Long> alreadyInLibrary = new ArrayList<>();
        List<Long> removedFromShopping = new ArrayList<>();
        List<Long> skipped = new ArrayList<>();

        for (Long bookId : bookIds) {
            Optional<UserBookMapEntity> shopping =
                    userBookMapRepository.findByUserIdAndBookIdAndStatus(
                            userId, bookId, BookActivityStatus.SHOPPING);

            if (OP_REMOVE_FROM_SHOPPING.equals(operation)) {
                if (shopping.isEmpty()) {
                    skipped.add(bookId);
                    continue;
                }
                removeActivity(shopping.get());
                removedFromShopping.add(bookId);
                continue;
            }

            // TRANSFER_TO_LIBRARY
            if (shopping.isEmpty()) {
                skipped.add(bookId);
                continue;
            }

            Optional<UserBookMapEntity> library =
                    userBookMapRepository.findByUserIdAndBookIdAndStatus(
                            userId, bookId, BookActivityStatus.LIBRARY);
            if (library.isPresent()) {
                alreadyInLibrary.add(bookId);
            } else {
                // LIBRARY ekle — READ/COMPLETED/rating/yorum/tarihe dokunma
                resolveStatusConflicts(userId, bookId, BookActivityStatus.LIBRARY);
                addActivity(userId, bookId, BookActivityStatus.LIBRARY, null);
                transferred.add(bookId);
            }

            // SHOPPING'i her durumda kaldır (idempotent yeniden çağrıda shopping zaten yok → skip)
            userBookMapRepository
                    .findByUserIdAndBookIdAndStatus(userId, bookId, BookActivityStatus.SHOPPING)
                    .ifPresent(map -> {
                        removeActivity(map);
                        removedFromShopping.add(bookId);
                    });
        }

        int succeeded = OP_REMOVE_FROM_SHOPPING.equals(operation)
                ? removedFromShopping.size()
                : transferred.size() + alreadyInLibrary.size();

        return ShoppingBulkResultDto.builder()
                .operation(operation)
                .transferred(transferred)
                .alreadyInLibrary(alreadyInLibrary)
                .removedFromShopping(removedFromShopping)
                .skipped(skipped)
                .requested(bookIds.size())
                .succeeded(succeeded)
                .build();
    }
}
