package org.hk.flixly.controller;

import org.hk.flixly.model.UserDiscoveryDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.service.UserDiscoveryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@CrossOrigin
@RestController
@RequestMapping("/users")
public class UserDiscoveryController {

    private final UserDiscoveryService userDiscoveryService;
    private final UserRepository userRepository;

    public UserDiscoveryController(UserDiscoveryService userDiscoveryService, UserRepository userRepository) {
        this.userDiscoveryService = userDiscoveryService;
        this.userRepository = userRepository;
    }

    @GetMapping("/search")
    public List<UserDiscoveryDto> search(
            @RequestParam("q") String q,
            @RequestParam(defaultValue = "20") int limit,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long viewerId = resolveUserId(userDetails);
        return userDiscoveryService.search(q, viewerId, limit);
    }

    @GetMapping("/suggested")
    public List<UserDiscoveryDto> suggested(
            @RequestParam(defaultValue = "20") int limit,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long viewerId = resolveUserId(userDetails);
        return userDiscoveryService.suggested(viewerId, limit);
    }

    private Long resolveUserId(UserDetails userDetails) {
        if (userDetails == null) {
            return null;
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .map(UserEntity::getId)
                .orElse(null);
    }
}
