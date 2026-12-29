package com.smartlogistics.security;

import com.lambdaworks.crypto.SCryptUtil;
import org.springframework.stereotype.Component;

/**
 * Hashes and verifies passwords using salted SCrypt (N=32768, r=8, p=1).
 */
@Component
public class PasswordHasher {

    private static final int SCRYPT_N = 32768;
    private static final int SCRYPT_R = 8;
    private static final int SCRYPT_P = 1;

    public String hash(String rawPassword) {
        return SCryptUtil.scrypt(rawPassword, SCRYPT_N, SCRYPT_R, SCRYPT_P);
    }

    public boolean verify(String rawPassword, String storedHash) {
        return rawPassword != null && storedHash != null && isScryptHash(storedHash)
                && SCryptUtil.check(rawPassword, storedHash);
    }

    public boolean isScryptHash(String hash) {
        return hash != null && hash.startsWith("$s0$");
    }
}
