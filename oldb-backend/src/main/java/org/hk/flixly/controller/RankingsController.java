package org.hk.flixly.controller;

import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.enums.BestsellerListType;
import org.hk.flixly.service.BestsellerListService;
import org.hk.flixly.service.MostReadRankingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/rankings")
public class RankingsController {

    private final BestsellerListService bestsellerListService;
    private final MostReadRankingService mostReadRankingService;

    public RankingsController(
            BestsellerListService bestsellerListService,
            MostReadRankingService mostReadRankingService) {
        this.bestsellerListService = bestsellerListService;
        this.mostReadRankingService = mostReadRankingService;
    }

    @GetMapping("/bestsellers/{listType}")
    public ResponseEntity<?> bestsellers(@PathVariable String listType) {
        String type = listType != null ? listType.trim().toUpperCase() : "";
        if (!BestsellerListType.isValid(type)) {
            return ResponseEntity.badRequest().body(Map.of("message", "listType WEEKLY veya MONTHLY olmalı."));
        }
        RankedShelfDto shelf = bestsellerListService.publishedShelf(type);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("available", shelf != null);
        body.put("shelf", shelf);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/most-read")
    public ResponseEntity<?> mostRead(@RequestParam(defaultValue = "month") String period) {
        RankedShelfDto shelf;
        if ("year".equalsIgnoreCase(period) || MostReadRankingService.PERIOD_THIS_YEAR.equalsIgnoreCase(period)) {
            shelf = mostReadRankingService.thisYear();
        } else {
            shelf = mostReadRankingService.thisMonth();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("available", shelf != null);
        body.put("shelf", shelf);
        return ResponseEntity.ok(body);
    }
}
