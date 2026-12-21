package com.smartlogistics.config;

import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import com.smartlogistics.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;

    public DataSeeder(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public void run(String... args) {
        String defaultHash = sha256("password123");
        List<User> demoUsers = List.of(
                new User("client1", defaultHash, Role.CLIENT),
                new User("courier1", defaultHash, Role.COURIER),
                new User("admin1", defaultHash, Role.ADMIN)
        );
        for (User demoUser : demoUsers) {
            if (userRepository.findByUsername(demoUser.getUsername()).isEmpty()) {
                userRepository.save(demoUser);
            }
        }
    }

    public static String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
