package org.hk.flixly.controller;

import org.hk.flixly.model.EditorialShelfDto;
import org.hk.flixly.service.BookCommunityStatsService;
import org.hk.flixly.service.EditorialShelfService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/discover")
public class DiscoverCollectionsController {

    private final EditorialShelfService editorialShelfService;
    private final BookCommunityStatsService statsService;

    public DiscoverCollectionsController(
            EditorialShelfService editorialShelfService,
            BookCommunityStatsService statsService) {
        this.editorialShelfService = editorialShelfService;
        this.statsService = statsService;
    }

    @GetMapping("/collections")
    public Map<String, Object> collections() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", editorialShelfService.publishedDiscoverShelves());
        return body;
    }

    @GetMapping("/collections/{id}")
    public ResponseEntity<?> collection(@PathVariable Long id) {
        try {
            EditorialShelfDto shelf = editorialShelfService.publishedPublicShelf(id);
            statsService.attachCommunity(shelf.getBooks());
            return ResponseEntity.ok(shelf);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }
}
