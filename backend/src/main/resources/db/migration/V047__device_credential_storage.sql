-- Versioned authenticated ciphertext may exceed the old 255-character limit.
ALTER TABLE device_configs ALTER COLUMN password_encrypted TYPE TEXT;
