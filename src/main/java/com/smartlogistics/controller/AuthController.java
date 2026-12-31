package com.smartlogistics.controller;

import com.smartlogistics.dto.LoginRequestDTO;
import com.smartlogistics.dto.LoginResponseDTO;
import com.smartlogistics.model.User;
import com.smartlogistics.security.Authenticator;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final Authenticator authenticator;

    public AuthController(Authenticator authenticator) {
        this.authenticator = authenticator;
    }

    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO request) {
        // AuthResult is a record that contains the token, the user and the expiration
        // time in seconds
        Authenticator.AuthResult result = authenticator.authenticate(
                request.username(),
                request.password());
        User user = result.user();
        return new LoginResponseDTO(
                result.token(),
                user.getId(),
                user.getUsername(),
                user.getRole(),
                result.expiresInSeconds());
    }
}
