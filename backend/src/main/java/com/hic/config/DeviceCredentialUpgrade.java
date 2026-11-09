package com.hic.config;

import com.hic.util.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DeviceCredentialUpgrade implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final EncryptionUtil cipher;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbc.query("SELECT id, password_encrypted FROM device_configs WHERE password_encrypted IS NOT NULL FOR UPDATE", rs -> {
            String stored = rs.getString("password_encrypted");
            String plaintext = cipher.decrypt(stored);
            if (!stored.startsWith("ENC2:")) {
                jdbc.update("UPDATE device_configs SET password_encrypted = ? WHERE id = ?",
                        cipher.encrypt(plaintext), rs.getLong("id"));
            }
        });
    }
}
