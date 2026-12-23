package com.smartlogistics.config;

import com.lambdaworks.crypto.SCryptUtil;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import com.smartlogistics.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final int SCRYPT_N = 32768;
    private static final int SCRYPT_R = 8;
    private static final int SCRYPT_P = 1;
    private static final String DEFAULT_PASSWORD = "password123";

    private record SeedUser(String username, Role role) {
    }

    private final UserRepository userRepository;

    public DataSeeder(UserRepository userRepository) {
        this.userRepository = userRepository;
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
                userRepository.save(new User(seed.username(), hashPassword(DEFAULT_PASSWORD), seed.role()));
            } else if (!isScryptHash(existing.get().getPasswordHash())) {
                User user = existing.get();
                user.setPasswordHash(hashPassword(DEFAULT_PASSWORD));
                userRepository.save(user);
            }
        }
    }

    public static String hashPassword(String raw) {
        return SCryptUtil.scrypt(raw, SCRYPT_N, SCRYPT_R, SCRYPT_P);
    }

    public static boolean verifyPassword(String raw, String storedHash) {
        return storedHash != null && isScryptHash(storedHash) && SCryptUtil.check(raw, storedHash);
    }

    private static boolean isScryptHash(String hash) {
        return hash != null && hash.startsWith("$s0$");
    }
}
