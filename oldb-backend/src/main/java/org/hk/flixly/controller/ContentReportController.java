package org.hk.flixly.controller;

import org.hk.flixly.model.ContentReportDto;
import org.hk.flixly.model.CreateReportRequest;
import org.hk.flixly.service.ContentReportService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@CrossOrigin
@RestController
@RequestMapping("/reports")
public class ContentReportController {

    private final ContentReportService contentReportService;

    public ContentReportController(ContentReportService contentReportService) {
        this.contentReportService = contentReportService;
    }

    @PostMapping
    public ContentReportDto create(
            @RequestBody CreateReportRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            return contentReportService.create(userDetails, request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
