package org.hk.flixly.controller;

import org.hk.flixly.model.AdminDashboardDto;
import org.hk.flixly.model.ContentReportDto;
import org.hk.flixly.model.ResolveReportRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.service.AdminDashboardService;
import org.hk.flixly.service.ContentReportService;
import org.hk.flixly.service.NotificationService;
import org.hk.flixly.service.OpenLibraryImportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

@CrossOrigin
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasAnyRole('ADMIN','MODERATOR')")
public class AdminController {

    private final UserRepository userRepository;
    private final OpenLibraryImportService openLibraryImportService;
    private final NotificationService notificationService;
    private final ContentReportService contentReportService;
    private final AdminDashboardService adminDashboardService;

    public AdminController(
            UserRepository userRepository,
            OpenLibraryImportService openLibraryImportService,
            NotificationService notificationService,
            ContentReportService contentReportService,
            AdminDashboardService adminDashboardService) {
        this.userRepository = userRepository;
        this.openLibraryImportService = openLibraryImportService;
        this.notificationService = notificationService;
        this.contentReportService = contentReportService;
        this.adminDashboardService = adminDashboardService;
    }

    @GetMapping("/dashboard")
    public AdminDashboardDto dashboard() {
        return adminDashboardService.getOverview();
    }

    @GetMapping("/reports")
    public List<ContentReportDto> listReports(
            @RequestParam(defaultValue = "PENDING") String status) {
        try {
            if ("PENDING".equalsIgnoreCase(status)) {
                return contentReportService.listPending();
            }
            return contentReportService.listByStatus(status);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PostMapping("/reports/{id}/resolve")
    public ContentReportDto resolveReport(
            @PathVariable Long id,
            @RequestBody(required = false) ResolveReportRequest body,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            return contentReportService.resolve(userDetails, id, body != null ? body : new ResolveReportRequest());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> staffDeleteComment(
            @PathVariable Long commentId,
            @RequestParam(required = false) String note,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            contentReportService.staffDeleteComment(userDetails, commentId, note);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /** Open Library'den katalog import / zenginleştirme */
    @PostMapping("/catalog/import-open-library")
    public OpenLibraryImportService.ImportResult importOpenLibrary() {
        return openLibraryImportService.importCatalog();
    }

    @GetMapping("/pending-avatars")
    public List<Map<String, Object>> getPendingAvatars() {
        return StreamSupport.stream(userRepository.findAll().spliterator(), false)
                .filter(u -> u.getPendingAvatarUrl() != null && !u.getPendingAvatarUrl().isBlank())
                .map(u -> Map.<String, Object>of(
                        "userId", u.getId(),
                        "username", u.getProfilName(),
                        "pendingAvatarUrl", u.getPendingAvatarUrl(),
                        "currentAvatarUrl", u.getAvatarUrl() != null ? u.getAvatarUrl() : ""
                ))
                .toList();
    }

    @PostMapping("/pending-avatars/{userId}/approve")
    public ResponseEntity<Void> approveAvatar(@PathVariable Long userId) {
        userRepository.findById(userId.intValue()).ifPresent(user -> {
            user.setAvatarUrl(user.getPendingAvatarUrl());
            user.setPendingAvatarUrl(null);
            userRepository.save(user);
            notificationService.notifyAvatarDecision(user.getId(), true);
        });
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/pending-avatars/{userId}/reject")
    public ResponseEntity<Void> rejectAvatar(@PathVariable Long userId) {
        userRepository.findById(userId.intValue()).ifPresent(user -> {
            user.setPendingAvatarUrl(null);
            userRepository.save(user);
            notificationService.notifyAvatarDecision(user.getId(), false);
        });
        return ResponseEntity.ok().build();
    }

    @GetMapping("/users")
    public List<Map<String, Object>> getAllUsers() {
        return StreamSupport.stream(userRepository.findAll().spliterator(), false)
                .map(u -> Map.<String, Object>of(
                        "userId", u.getId(),
                        "username", u.getProfilName(),
                        "email", u.getUsername(),
                        "role", u.getRole() != null ? u.getRole() : "USER",
                        "status", u.isStatus(),
                        "contributionPoint", u.getContributionPoint(),
                        "avatarUrl", u.getAvatarUrl() != null ? u.getAvatarUrl() : "",
                        "pendingAvatarUrl", u.getPendingAvatarUrl() != null ? u.getPendingAvatarUrl() : ""
                ))
                .toList();
    }

    @PatchMapping("/users/{userId}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateUserRole(
            @PathVariable Long userId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (!(userDetails instanceof UserEntity actor) || !UserRole.isAdmin(actor.getRole())) {
            return ResponseEntity.status(403).body(Map.of("message", "Sadece admin rol değiştirebilir"));
        }
        String raw = body.get("role");
        UserRole next = UserRole.from(raw);
        return userRepository.findById(userId.intValue())
                .map(user -> {
                    user.setRole(next.name());
                    userRepository.save(user);
                    return ResponseEntity.ok(Map.of(
                            "userId", user.getId(),
                            "role", user.getRole()
                    ));
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
