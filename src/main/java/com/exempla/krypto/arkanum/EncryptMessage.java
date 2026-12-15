package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.crypto.SecretWithEncapsulation;
import org.bouncycastle.crypto.kems.MLKEMGenerator;
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Application-level post-quantum encryption.
 *
 * <p>Encrypts a payload for the target application with the target's ML-KEM
 * public key. The KEM shared secret is fed through HKDF-SHA256 and the payload
 * is encrypted with AES-256-GCM.</p>
 *
 * <p>This is the counterpart of signing: for signing you use the <em>source</em>
 * application key pair (sign with its private key, verify with its public key),
 * while for encryption you use the <em>target</em> application key pair (encrypt
 * with its public key, decrypt with its private key).</p>
 */
public class EncryptMessage {

    public static void main(String... args) throws Exception {

        if(args.length != 3) {
            System.out.println("Usage: EncryptMessage <public-key.pem> <plaintext-file> <ciphertext-file>");
            System.exit(1);
        }

        Path keyFile = Paths.get(args[0]);
        Path plaintext = Paths.get(args[1]);
        Path ciphertextFile = Paths.get(args[2]);

        Provider provider = new BouncyCastleProvider();
        PublicKey publicKey = readPublicKey(keyFile, provider);
        MLKEMPublicKeyParameters kemKey = (MLKEMPublicKeyParameters) PublicKeyFactory.createKey(publicKey.getEncoded());

        System.out.printf("Encrypting %s with %s...%n", plaintext, publicKey.getAlgorithm());

        SecureRandom random = new SecureRandom();
        SecretWithEncapsulation encapsulated = new MLKEMGenerator(random).generateEncapsulated(kemKey);
        byte[] secret = encapsulated.getSecret();
        byte[] encapsulation = encapsulated.getEncapsulation();

        try {
            byte[] salt = randomBytes(random, KemMessage.SALT_LENGTH);
            byte[] iv = randomBytes(random, KemMessage.IV_LENGTH);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", provider);
            cipher.init(Cipher.ENCRYPT_MODE, KemMessage.deriveKey(secret, salt),
                    new GCMParameterSpec(KemMessage.GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(Files.readAllBytes(plaintext));

            KemMessage.write(ciphertextFile, publicKey.getAlgorithm(), salt, iv, encapsulation, ciphertext);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }

        System.out.println("Ciphertext written to " + ciphertextFile);
        System.out.println("All operations completed!");
    }

    private static byte[] randomBytes(SecureRandom random, int length) {

        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private static PublicKey readPublicKey(Path file, Provider provider) throws Exception {

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.US_ASCII);
             PEMParser parser = new PEMParser(reader)) {

            Object object = parser.readObject();
            if(object instanceof SubjectPublicKeyInfo) {
                return new JcaPEMKeyConverter().setProvider(provider)
                        .getPublicKey((SubjectPublicKeyInfo) object);
            }
            throw new IllegalArgumentException("The file must contain a PEM public key.");
        }
    }
}
