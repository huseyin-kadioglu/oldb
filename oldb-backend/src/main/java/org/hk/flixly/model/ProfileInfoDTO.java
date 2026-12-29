package org.hk.flixly.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hk.flixly.model.entity.BookEntity;

import java.util.List;

@Setter
@Getter
@NoArgsConstructor
public class ProfileInfoDTO {
    private Long userId;
    private String username;
    private String email;
    private String bio;
    private String location;
    private String profileName;
    private double pagePerDay;
    private Integer bookRead;
    private Integer bookReadThisYear;
    private Integer bookReadThisMonth;
    private Integer totalPagesRead;
    private Integer totalPagesReadThisYear;
    private Integer totalPagesReadThisMonth;
    private Double pagePerDayThisMonth;
    /** Bu yıl / ay KPI'ya giren (tarihli) okuma sayısı */
    private Integer datedReadCountThisYear;
    private Integer datedReadCountThisMonth;
    /** Bu yıl tarihli (start+end) kitap / gün; kayıt yoksa null */
    private Double booksPerDayThisYear;
    /** Kullanıcının verdiği puanların ortalaması (0–5); puan yoksa null */
    private Double averageRating;
    /** Ardışık gün okuma/aktivite serisi */
    private Integer readingStreak;
    /** Uygulamaya art arda giriş günü. Okuma serisinden bağımsızdır. */
    private Integer loginStreak;
    /** Kullanıcının belirlediği yıllık kitap hedefi; null = yok */
    private Integer yearlyBookGoal;
    /** Bu yıl verilen puanlar arasında en sık görülen (0.5 adımlı); yoksa null */
    private Double mostFrequentRating;
    private List<BookEntity> favoriteBooks;
    private List<BookEntity> readList;
    private List<BookEntity> completedBooks;
    private List<BookEntity> readBooks;
    private List<BookEntity> libraryBooks;
    private List<BookEntity> shoppingBooks;
    private List<ContinueReadingDto> continueReading;
    private List<ChallengeProgressDto> challenges;
    /** @deprecated Profil özeti için featuredBadge + earnedBadgeCount kullanın */
    private List<BadgeProgressDto> earnedBadges;
    private FeaturedBadgeDto featuredBadge;
    private Integer earnedBadgeCount;
    private boolean canViewReaderProfile;
    private List<GenrePreferenceDto> genrePreferences;
    private List<UserActivityWithBookDTO> recentActivity;
    private List<ReviewWithBookInfoDto> reviews;
    private Integer contributionPoint;
    private String role;
    private String avatarUrl;
    private String pendingAvatarUrl;
    private boolean canUploadAvatar;
    /** ADMIN / MODERATOR / PRO — katkı puanı kapılarını bypass eder */
    private boolean scoreBypass;
    /** Okunan kitaplardan seçilen, sıralı profil vitrini. Raf favorilerinden bağımsızdır. */
    private List<FeaturedBookDto> featuredBooks;
    /** Profile showcase slots (book + personal quote). */
    private List<ProfileShowcaseDto> showcases;
    /** Max showcase slots for this profile's role (1 free / 3 pro). */
    private int showcaseLimit;
}
