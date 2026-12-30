package com.exempla.krypto.arkanum;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;


class EncryptDecryptMessageTest {

    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024"})
    void encryptsAndDecryptsWithGeneratedKeys(String algorithm) throws Exception {

        CommandTestSupport.EncryptionKeys appB = CommandTestSupport.generateEncryption(
                directory, "appB", algorithm);
        String message = "hello post-quantum encryption";
        Path plaintext = write("plaintext.txt", message);
        Path ciphertext = directory.resolve("message.enc");
        Path decrypted = directory.resolve("decrypted.txt");

        CommandTestSupport.Result encrypted = encrypt(appB.publicKey, plaintext, ciphertext);
        assertEquals(0, encrypted.exitCode, encrypted.output);
        assertTrue(Files.exists(ciphertext));
        assertTrue(encrypted.output.contains("All operations completed!"), encrypted.output);
        assertFalse(Arrays.equals(Files.readAllBytes(plaintext), Files.readAllBytes(ciphertext)));

        CommandTestSupport.Result decryptedResult = decrypt(appB, ciphertext, decrypted);
        assertEquals(0, decryptedResult.exitCode, decryptedResult.output);
        assertTrue(decryptedResult.output.contains("All operations completed!"), decryptedResult.output);
        assertEquals(message, new String(Files.readAllBytes(decrypted), StandardCharsets.UTF_8));
    }

    @Test
    void encryptsWithRecipientKeySoSenderCannotDecrypt() throws Exception {

        CommandTestSupport.EncryptionKeys appA = CommandTestSupport.generateEncryption(directory, "appA", "ML-KEM-768");
        CommandTestSupport.EncryptionKeys appB = CommandTestSupport.generateEncryption(directory, "appB", "ML-KEM-768");
        Path plaintext = write("payload.txt", "transfer 100 EUR");
        Path ciphertext = directory.resolve("message.enc");
        Path decrypted = directory.resolve("decrypted.txt");

        assertEquals(0, encrypt(appB.publicKey, plaintext, ciphertext).exitCode);

        CommandTestSupport.Result result = decrypt(appA, ciphertext, decrypted);
        assertEquals(2, result.exitCode, result.output);
        assertTrue(result.output.contains("FAILED"), result.output);
        assertFalse(Files.exists(decrypted));
    }

    @Test
    void detectsTamperedCiphertext() throws Exception {

        CommandTestSupport.EncryptionKeys appB = CommandTestSupport.generateEncryption(directory, "appB");
        Path plaintext = write("payload.txt", "transfer 100 EUR");
        Path ciphertext = directory.resolve("message.enc");
        Path decrypted = directory.resolve("decrypted.txt");
        assertEquals(0, encrypt(appB.publicKey, plaintext, ciphertext).exitCode);

        byte[] tampered = Files.readAllBytes(ciphertext);
        tampered[tampered.length - 1] ^= 0x01;
        Files.write(ciphertext, tampered);

        CommandTestSupport.Result result = decrypt(appB, ciphertext, decrypted);
        assertEquals(2, result.exitCode, result.output);
        assertTrue(result.output.contains("FAILED"), result.output);
        assertFalse(Files.exists(decrypted));
    }

    @Test
    void detectsMismatchedAlgorithm() throws Exception {

        CommandTestSupport.EncryptionKeys appA = CommandTestSupport.generateEncryption(directory, "appA", "ML-KEM-512");
        CommandTestSupport.EncryptionKeys appB = CommandTestSupport.generateEncryption(directory, "appB", "ML-KEM-768");
        Path plaintext = write("payload.txt", "payload");
        Path ciphertext = directory.resolve("message.enc");
        Path decrypted = directory.resolve("decrypted.txt");

        assertEquals(0, encrypt(appB.publicKey, plaintext, ciphertext).exitCode);

        CommandTestSupport.Result result = decrypt(appA, ciphertext, decrypted);
        assertEquals(2, result.exitCode, result.output);
        assertTrue(result.output.contains("FAILED"), result.output);
        assertFalse(Files.exists(decrypted));
    }

    private Path write(String name, String content) throws Exception {

        Path file = directory.resolve(name);
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private CommandTestSupport.Result encrypt(Path publicKey, Path plaintext, Path ciphertext) throws Exception {

        return CommandTestSupport.run(directory, "",
                EncryptMessage.class.getName(),
                publicKey.toString(), plaintext.toString(), ciphertext.toString());
    }

    private CommandTestSupport.Result decrypt(CommandTestSupport.EncryptionKeys keys,
                                              Path ciphertext, Path plaintext) throws Exception {

        return CommandTestSupport.run(directory,
                new String(keys.password) + System.lineSeparator(),
                DecryptMessage.class.getName(),
                keys.privateKey.toString(), ciphertext.toString(), plaintext.toString());
    }
}
