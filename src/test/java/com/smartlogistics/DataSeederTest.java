package com.smartlogistics;

import com.smartlogistics.config.DataSeeder;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import com.smartlogistics.repository.UserRepository;
import com.smartlogistics.security.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DataSeederTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private PasswordHasher passwordHasher;

    @Test
    void seedsDemoUsersIdempotentlyWithSaltedScryptHashes() {
        long countBefore = userRepository.count();
        assertTrue(countBefore >= 3);

        User client = userRepository.findByUsername("client1").orElseThrow();
        assertEquals(Role.CLIENT, client.getRole());

        User courier = userRepository.findByUsername("courier1").orElseThrow();
        assertEquals(Role.COURIER, courier.getRole());

        User admin = userRepository.findByUsername("admin1").orElseThrow();
        assertEquals(Role.ADMIN, admin.getRole());

        // Verify SCrypt password hashing with unique per-user random salt
        assertTrue(passwordHasher.verify("password123", client.getPasswordHash()));
        assertTrue(passwordHasher.verify("password123", courier.getPasswordHash()));
        assertTrue(passwordHasher.verify("password123", admin.getPasswordHash()));
        assertFalse(passwordHasher.verify("wrong-password", client.getPasswordHash()));
        assertNotEquals(client.getPasswordHash(), courier.getPasswordHash());
        assertNotEquals(client.getPasswordHash(), admin.getPasswordHash());

        // Re-running the seeder must not duplicate users
        dataSeeder.run();
        assertEquals(countBefore, userRepository.count());
    }
}
