package com.smartlogistics.config;

import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import com.smartlogistics.repository.UserRepository;
import com.smartlogistics.security.PasswordHasher;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final String DEFAULT_PASSWORD = "password123";

    private record SeedUser(String username, Role role) {
    }

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;

    public DataSeeder(UserRepository userRepository, PasswordHasher passwordHasher) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
    }

    @Override
    public void run(String... args) {
        List<SeedUser> demoUsers = List.of(
                new SeedUser("client1", Role.CLIENT),
                new SeedUser("courier1", Role.COURIER),
                new SeedUser("admin1", Role.ADMIN)
        );
        for (SeedUser seed : demoUsers) {
            Optional<User> existing = userRepository.findByUsername(seed.username());
            if (existing.isEmpty()) {
                userRepository.save(new User(seed.username(), passwordHasher.hash(DEFAULT_PASSWORD), seed.role()));
            } else if (!passwordHasher.isScryptHash(existing.get().getPasswordHash())) {
                User user = existing.get();
                user.setPasswordHash(passwordHasher.hash(DEFAULT_PASSWORD));
                userRepository.save(user);
            }
        }
    }
}
