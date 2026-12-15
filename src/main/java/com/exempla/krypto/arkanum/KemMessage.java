package com.exempla.krypto.arkanum;

import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;

import javax.crypto.spec.SecretKeySpec;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Shared envelope and key-derivation helpers for the ML-KEM based
 * {@link EncryptMessage} and {@link DecryptMessage} commands.
 *
 * <p>The encrypted file contains the ML-KEM algorithm name, a random HKDF salt,
 * the AES-GCM IV, the ML-KEM encapsulation and the AES-GCM ciphertext.</p>
 */
final class KemMessage {

    static final byte[] MAGIC = {'Z', 'K', 'E', 'M'};
    static final int VERSION = 1;
    static final int SALT_LENGTH = 32;
    static final int IV_LENGTH = 12;
    static final int GCM_TAG_BITS = 128;

    private static final byte[] HKDF_INFO = "zert-mlkem-aes-gcm".getBytes(StandardCharsets.UTF_8);

    private KemMessage() {
    }

    static SecretKeySpec deriveKey(byte[] secret, byte[] salt) {

        HKDFBytesGenerator generator = new HKDFBytesGenerator(new SHA256Digest());
        generator.init(new HKDFParameters(secret, salt, HKDF_INFO));

        byte[] key = new byte[32];
        generator.generateBytes(key, 0, key.length);
        return new SecretKeySpec(key, "AES");
    }

    static void write(Path file, String algorithm, byte[] salt, byte[] iv,
                      byte[] encapsulation, byte[] ciphertext) throws IOException {

        try (OutputStream outputStream = Files.newOutputStream(file);
             DataOutputStream output = new DataOutputStream(outputStream)) {
            output.write(MAGIC);
            output.writeByte(VERSION);
            output.writeUTF(algorithm);
            writeField(output, salt);
            writeField(output, iv);
            writeField(output, encapsulation);
            writeField(output, ciphertext);
        }
    }

    static Envelope read(Path file) throws IOException {

        try (InputStream inputStream = Files.newInputStream(file);
             DataInputStream input = new DataInputStream(inputStream)) {
            byte[] magic = new byte[MAGIC.length];
            input.readFully(magic);
            if(!Arrays.equals(magic, MAGIC)) {
                throw new IllegalArgumentException("The file is not a Zert encrypted message.");
            }
            int version = input.readUnsignedByte();
            if(version != VERSION) {
                throw new IllegalArgumentException("Unsupported encrypted message version " + version + ".");
            }
            String algorithm = input.readUTF();
            byte[] salt = readField(input);
            byte[] iv = readField(input);
            byte[] encapsulation = readField(input);
            byte[] ciphertext = readField(input);
            return new Envelope(algorithm, salt, iv, encapsulation, ciphertext);
        }
    }

    private static void writeField(DataOutputStream output, byte[] value) throws IOException {

        output.writeInt(value.length);
        output.write(value);
    }

    private static byte[] readField(DataInputStream input) throws IOException {

        int length = input.readInt();
        if(length < 0) {
            throw new IllegalArgumentException("Invalid encrypted message field length " + length + ".");
        }
        byte[] value = new byte[length];
        input.readFully(value);
        return value;
    }

    static final class Envelope {

        final String algorithm;
        final byte[] salt;
        final byte[] iv;
        final byte[] encapsulation;
        final byte[] ciphertext;

        Envelope(String algorithm, byte[] salt, byte[] iv, byte[] encapsulation, byte[] ciphertext) {
            this.algorithm = algorithm;
            this.salt = salt;
            this.iv = iv;
            this.encapsulation = encapsulation;
            this.ciphertext = ciphertext;
        }
    }
}
