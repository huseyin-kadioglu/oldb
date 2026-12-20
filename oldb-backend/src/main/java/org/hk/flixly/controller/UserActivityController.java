package org.hk.flixly.controller;

import org.hk.flixly.model.ActivityDto;
import org.hk.flixly.model.ShoppingBulkRequest;
import org.hk.flixly.model.ShoppingBulkResultDto;
import org.hk.flixly.model.entity.UserActivityEntity;
import org.hk.flixly.service.UserActivityService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/userActivity")
public class UserActivityController {

    private final UserActivityService userActivityService;

    public UserActivityController(UserActivityService userActivityService) {
        this.userActivityService = userActivityService;
    }

    @PostMapping("/")
    public UserActivityEntity createActivity(@RequestBody ActivityDto activityDto, @AuthenticationPrincipal UserDetails userDetails) {
        return userActivityService.createActivity(activityDto, userDetails);
    }

    @PostMapping("/ghostMenu")
    public UserActivityEntity createActivityFromGhostMenu(@RequestBody ActivityDto activityDto, @AuthenticationPrincipal UserDetails userDetails){
        return userActivityService.createActivityFromGhostMenu(activityDto, userDetails);
    }

    @PostMapping("/shopping/bulk")
    public ResponseEntity<?> shoppingBulk(
            @RequestBody ShoppingBulkRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            ShoppingBulkResultDto result = userActivityService.bulkShopping(request, userDetails);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}
