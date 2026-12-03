package org.bank.bms.user.controller;

import org.bank.bms.user.dto.UserMeResponseDto;
import org.bank.bms.user.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserMeResponseDto> getMyProfile(
            @AuthenticationPrincipal Jwt jwt
    ) {
        String keycloakSubject = jwt.getSubject();
        UserMeResponseDto profile = userService.getMyProfile(keycloakSubject);
        return ResponseEntity.ok(profile);
    }
}