package org.hk.flixly.controller;

import org.hk.flixly.model.BlockedUserDto;
import org.hk.flixly.service.UserBlockService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/blocks")
public class UserBlockController {

    private final UserBlockService userBlockService;

    public UserBlockController(UserBlockService userBlockService) {
        this.userBlockService = userBlockService;
    }

    @GetMapping
    public List<BlockedUserDto> list(@AuthenticationPrincipal UserDetails userDetails) {
        return userBlockService.listBlocked(userDetails);
    }

    @GetMapping("/{username}")
    public Map<String, Boolean> status(
            @PathVariable String username,
            @AuthenticationPrincipal UserDetails userDetails) {
        return Map.of("blocked", userBlockService.isBlocking(userDetails, username));
    }

    @PostMapping("/{username}")
    public Map<String, Object> block(
            @PathVariable String username,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            userBlockService.block(userDetails, username);
            return Map.of("blocked", true, "username", username);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @DeleteMapping("/{username}")
    public Map<String, Object> unblock(
            @PathVariable String username,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            userBlockService.unblock(userDetails, username);
            return Map.of("blocked", false, "username", username);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
