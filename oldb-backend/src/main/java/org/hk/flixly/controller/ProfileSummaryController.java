package org.hk.flixly.controller;

import org.hk.flixly.model.AccountSettingsDto;
import org.hk.flixly.model.ChangePasswordRequest;
import org.hk.flixly.model.DailyReadCheckinDto;
import org.hk.flixly.model.DeleteAccountRequest;
import org.hk.flixly.model.FeaturedBookDto;
import org.hk.flixly.model.FeaturedBooksRequest;
import org.hk.flixly.model.FeaturedBadgeDto;
import org.hk.flixly.model.ProfileInfoDTO;
import org.hk.flixly.model.ProfileShowcaseDto;
import org.hk.flixly.model.ReadCheckinHistoryDto;
import org.hk.flixly.model.ShowcaseReorderRequest;
import org.hk.flixly.model.ShowcaseRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.service.AccountDeletionService;
import org.hk.flixly.service.DailyReadCheckinService;
import org.hk.flixly.service.GamificationService;
import org.hk.flixly.service.LoginStreakService;
import org.hk.flixly.service.ProfileFeaturedService;
import org.hk.flixly.service.ProfileService;
import org.hk.flixly.service.ProfileShowcaseService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/profile")
public class ProfileSummaryController {

    private final ProfileService profileService;
    private final DailyReadCheckinService dailyReadCheckinService;
    private final ProfileShowcaseService profileShowcaseService;
    private final ProfileFeaturedService profileFeaturedService;
    private final LoginStreakService loginStreakService;
    private final GamificationService gamificationService;
    private final UserRepository userRepository;
    private final AccountDeletionService accountDeletionService;

    public ProfileSummaryController(
            ProfileService profileService,
            DailyReadCheckinService dailyReadCheckinService,
            ProfileShowcaseService profileShowcaseService,
            ProfileFeaturedService profileFeaturedService,
            LoginStreakService loginStreakService,
            GamificationService gamificationService,
            UserRepository userRepository,
            AccountDeletionService accountDeletionService) {
        this.profileService = profileService;
        this.dailyReadCheckinService = dailyReadCheckinService;
        this.profileShowcaseService = profileShowcaseService;
        this.profileFeaturedService = profileFeaturedService;
        this.loginStreakService = loginStreakService;
        this.gamificationService = gamificationService;
        this.userRepository = userRepository;
        this.accountDeletionService = accountDeletionService;
    }

    @GetMapping("/")
    public ProfileInfoDTO findAll(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date
    ) {
        requireAuth(userDetails);
        return profileService.getProfileInfo(userDetails, date);
    }

    /** Günlük okuma tik’i — {username} path’inden önce tanımlanmalı */
    @GetMapping("/me/read-today")
    public DailyReadCheckinDto getReadToday(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date
    ) {
        return dailyReadCheckinService.getStatus(userDetails, date);
    }

    @PutMapping("/me/read-today")
    public DailyReadCheckinDto setReadToday(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, Object> body
    ) {
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "İstek gövdesi gerekli");
        }
        boolean checked = Boolean.TRUE.equals(body.get("checkedIn"))
                || Boolean.TRUE.equals(body.get("checkedInToday"));
        String date = body.get("date") != null ? String.valueOf(body.get("date")) : null;
        return dailyReadCheckinService.setToday(userDetails, date, checked);
    }

    @PostMapping("/showcases")
    public ProfileShowcaseDto createShowcase(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody ShowcaseRequest request
    ) {
        requireAuth(userDetails);
        try {
            return profileShowcaseService.create(request, userDetails);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PutMapping("/showcases/reorder")
    public List<ProfileShowcaseDto> reorderShowcases(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody ShowcaseReorderRequest request
    ) {
        requireAuth(userDetails);
        try {
            return profileShowcaseService.reorder(
                    request != null ? request.getIds() : null, userDetails);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PutMapping("/showcases/{id}")
    public ProfileShowcaseDto updateShowcase(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody ShowcaseRequest request
    ) {
        requireAuth(userDetails);
        try {
            return profileShowcaseService.update(id, request, userDetails);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @DeleteMapping("/showcases/{id}")
    public Map<String, String> deleteShowcase(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        requireAuth(userDetails);
        try {
            profileShowcaseService.delete(id, userDetails);
            return Map.of("status", "ok");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PutMapping("/featured-badge")
    public ResponseEntity<?> setFeaturedBadge(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, String> body
    ) {
        requireAuth(userDetails);
        UserEntity user = requireUser(userDetails);
        try {
            FeaturedBadgeDto dto = gamificationService.setFeaturedBadge(
                    user.getId(),
                    body != null ? body.get("badgeCode") : null
            );
            return ResponseEntity.ok(dto);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/featured-badge")
    public ResponseEntity<?> clearFeaturedBadge(@AuthenticationPrincipal UserDetails userDetails) {
        requireAuth(userDetails);
        UserEntity user = requireUser(userDetails);
        gamificationService.clearFeaturedBadge(user.getId());
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @PostMapping("/me/login-day")
    public java.util.Map<String, Object> recordLoginDay(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date
    ) {
        UserEntity user = requireUser(userDetails);
        int streak = loginStreakService.recordToday(user.getId(), date);
        gamificationService.evaluateAndPersist(user.getId());
        return java.util.Map.of("loginStreak", streak);
    }

    @GetMapping("/me/read-books")
    public List<FeaturedBookDto> readBooks(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String q
    ) {
        requireAuth(userDetails);
        return profileFeaturedService.readBooks(userDetails, q);
    }

    @PutMapping("/me/featured")
    public List<FeaturedBookDto> saveFeatured(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody FeaturedBooksRequest request
    ) {
        requireAuth(userDetails);
        try {
            return profileFeaturedService.replace(
                    userDetails,
                    request != null ? request.getBookIds() : null
            );
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @GetMapping("/{username}/read-checkins")
    public ReadCheckinHistoryDto getReadCheckins(
            @PathVariable String username,
            @RequestParam(required = false, defaultValue = "week") String range,
            @RequestParam(required = false) String date
    ) {
        return dailyReadCheckinService.getHistory(username, range, date);
    }

    @GetMapping("/{username}")
    public ProfileInfoDTO getProfile(
            @PathVariable String username,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date
    ) {
        return profileService.getProfileInfo(username, userDetails, date);
    }

    @PutMapping("/edit")
    public ProfileInfoDTO updateProfile(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody UpdateProfileRequest request
    ) {
        return profileService.updateProfileByEmail(
                userDetails.getUsername(),
                request
        );
    }

    @PostMapping(value = "/avatar", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileInfoDTO uploadAvatar(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file
    ) throws java.io.IOException {
        return profileService.uploadAvatar(userDetails.getUsername(), file);
    }

    @PutMapping("/change-password")
    public void changePassword(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody ChangePasswordRequest request
    ) {
        profileService.changePassword(userDetails.getUsername(), request);
    }

    @GetMapping("/account")
    public AccountSettingsDto accountSettings(@AuthenticationPrincipal UserDetails userDetails) {
        UserEntity user = requireUser(userDetails);
        String provider = user.getAuthProvider() == null || user.getAuthProvider().isBlank()
                ? "EMAIL"
                : user.getAuthProvider().trim().toUpperCase();
        boolean social = "GOOGLE".equals(provider) || "APPLE".equals(provider);
        return AccountSettingsDto.builder()
                .email(user.getEmail())
                .username(user.getProfilName())
                .fullName(user.getFullName())
                .authProvider(provider)
                .socialAccount(social)
                .canChangePassword(!social)
                .build();
    }

    @DeleteMapping("/account")
    public ResponseEntity<Map<String, String>> deleteAccount(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody DeleteAccountRequest request
    ) {
        requireAuth(userDetails);
        accountDeletionService.deleteAccount(userDetails, request);
        return ResponseEntity.ok(Map.of("message", "Hesabınız silindi."));
    }

    @GetMapping("/{username}/list/{listType}")
    public List<BookEntity> getBookList(
            @PathVariable String username,
            @PathVariable String listType) {
        return profileService.getBookListByStatus(username, listType.toUpperCase(java.util.Locale.ROOT));
    }

    private void requireAuth(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Giriş gerekli");
        }
    }

    private UserEntity requireUser(UserDetails userDetails) {
        requireAuth(userDetails);
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Kullanıcı bulunamadı"));
    }
}
