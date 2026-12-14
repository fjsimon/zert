package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8EncryptorBuilder;
import org.bouncycastle.operator.OutputEncryptor;

import java.io.FileWriter;
import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.util.Base64;

/**
 * Generates an ML-KEM key pair for application-level post-quantum encryption.
 *
 * <p>The public key is written unencrypted to {@code <app>_encryption_public_key.pem}
 * and is shared with peers that want to encrypt payloads for this application. The
 * private key is written password-protected to {@code <app>_encryption_private_key.pem}
 * and is used by {@link DecryptMessage}.</p>
 *
 * <p>ML-KEM is a key-encapsulation mechanism, not a signature algorithm, so this
 * key pair is deliberately independent from the ML-DSA/SLH-DSA keys produced by
 * {@link GenPostQuantumKeys}.</p>
 */
public class GenEncryptionKeys {

    private static final char[] PRIVATE_KEY_PASSWORD = createPassword().toCharArray();
    private static String appName;
    private static String keyAlgorithm;

    public static void main(String... args) throws Exception {

        if(args.length < 1 || args.length > 2) {
            System.out.println("Usage: GenEncryptionKeys <app-name> [ML-KEM-512|ML-KEM-768|ML-KEM-1024]");
            System.exit(1);
        }

        if(args[0] == null || args[0].trim().isEmpty()) {
            System.out.println("Please provide 1 non-empty argument, the application name");
            System.exit(2);
        }

        appName = args[0];
        configureAlgorithm(args.length == 2 ? args[1] : "ML-KEM-768");

        Provider bcProvider = new BouncyCastleProvider();
        Security.addProvider(bcProvider);

        System.out.printf("Generating %s key pair ... %n", keyAlgorithm);
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(keyAlgorithm, bcProvider);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        System.out.println("Private key generated successfully.");

        System.out.printf("Exporting private key to %s...%n", getPrivateKeyFile());
        exportPrivateKeyToPem(keyPair, bcProvider);
        System.out.println("Private key exported successfully.");

        System.out.printf("Exporting public key to %s...%n", getPublicKeyFile());
        exportPublicKeyToPem(keyPair);
        System.out.println("Public key exported successfully.");

        System.out.printf("Password for private key file %s %n", new String(PRIVATE_KEY_PASSWORD));

        System.out.println("\n All operations completed!");
    }

    private static void exportPrivateKeyToPem(KeyPair keyPair, Provider provider) throws Exception {

        JceOpenSSLPKCS8EncryptorBuilder builder = new JceOpenSSLPKCS8EncryptorBuilder(
                new ASN1ObjectIdentifier(JceOpenSSLPKCS8EncryptorBuilder.AES_256_CBC));
        builder.setProvider(provider);
        builder.setPassword(PRIVATE_KEY_PASSWORD);
        builder.setIterationCount(100_000);
        OutputEncryptor encryptor = builder.build();

        try (JcaPEMWriter pemWriter = new JcaPEMWriter(new FileWriter(getPrivateKeyFile()))) {
            pemWriter.writeObject(new JcaPKCS8Generator(keyPair.getPrivate(), encryptor));
        }
    }

    private static void exportPublicKeyToPem(KeyPair keyPair) throws IOException {

        try (JcaPEMWriter pemWriter = new JcaPEMWriter(new FileWriter(getPublicKeyFile()))) {
            pemWriter.writeObject(keyPair.getPublic());
        }
    }

    private static String createPassword() {

        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    private static void configureAlgorithm(String algorithm) {

        if(algorithm == null) {
            System.out.println("Algorithm must be ML-KEM.");
            System.exit(3);
        }

        switch (algorithm.toUpperCase()) {
            case "ML-KEM":
            case "ML-KEM-768":
                keyAlgorithm = "ML-KEM-768";
                break;
            case "ML-KEM-512":
                keyAlgorithm = "ML-KEM-512";
                break;
            case "ML-KEM-1024":
                keyAlgorithm = "ML-KEM-1024";
                break;
            default:
                System.out.printf("Unsupported algorithm '%s'. Choose ML-KEM-512, ML-KEM-768 or ML-KEM-1024. %n", algorithm);
                System.exit(3);
        }
    }

    private static String getPrivateKeyFile() {

        return appName + "_encryption_private_key.pem";
    }

    private static String getPublicKeyFile() {

        return appName + "_encryption_public_key.pem";
    }
}
