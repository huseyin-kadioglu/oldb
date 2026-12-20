package org.hk.flixly.controller;

import org.hk.flixly.model.EditorialShelfDto;
import org.hk.flixly.model.EditorialShelfItemDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.service.EditorialShelfService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/admin/catalog/editorial-shelves")
@PreAuthorize("hasAnyRole('ADMIN','MODERATOR')")
public class EditorialShelfController {

    private final EditorialShelfService editorialShelfService;

    public EditorialShelfController(EditorialShelfService editorialShelfService) {
        this.editorialShelfService = editorialShelfService;
    }

    @GetMapping
    public ResponseEntity<?> list(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of("items", editorialShelfService.listAll()));
    }

    @GetMapping("/search-books")
    public ResponseEntity<?> searchBooks(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(defaultValue = "") String q) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of("items", editorialShelfService.searchCatalog(q)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.get(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<?> create(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody EditorialShelfDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.create(dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody EditorialShelfDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.update(id, dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{id}/items")
    public ResponseEntity<?> replaceItems(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody List<EditorialShelfItemDto> items) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.replaceItems(id, items, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<?> publish(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.publish(id, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{id}/unpublish")
    public ResponseEntity<?> unpublish(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(editorialShelfService.unpublish(id, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            editorialShelfService.delete(id);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    private boolean isStaff(UserDetails userDetails) {
        return userDetails instanceof UserEntity actor && UserRole.isStaff(actor.getRole());
    }

    private String actorName(UserDetails userDetails) {
        if (userDetails instanceof UserEntity u) {
            if (u.getUsername() != null && !u.getUsername().isBlank()) return u.getUsername();
            return u.getEmail();
        }
        return userDetails != null ? userDetails.getUsername() : null;
    }

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("message", "Bu işlem için yetkiniz yok."));
    }
}
