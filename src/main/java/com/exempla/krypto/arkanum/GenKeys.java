package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

public class GenKeys {

    // Password for the PFX (PKCS#12) file
    private static final char[] PFX_PASSWORD = createPassword().toCharArray();
    private static String appName;
    private static String keyAlgorithm;
    private static int keySize;
    private static String signatureAlgorithm;

    public static void main(String... args) throws Exception {

        if(args.length < 1 || args.length > 2) {
            System.out.println("Usage: GenKeys <app-name> [EC|RSA]");
            System.exit(1);
        }

        if(args[0] == null || args[0].trim().isEmpty()) {
            System.out.println("Please provide 1 non-empty argument, the application name");
            System.exit(2);
        }

        appName = args[0];
        configureAlgorithm(args.length == 2 ? args[1] : "EC");

        // 1. Add the Bouncy Castle security provider
        Provider bcProvider = new BouncyCastleProvider();
        Security.addProvider(bcProvider);

        // 2. Generate the selected key pair
        System.out.printf("Generating %s key pair ... %n", keyAlgorithm);
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(keyAlgorithm, bcProvider);
        keyPairGenerator.initialize(keySize);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        System.out.println("Private key generated successfully.");

        // 3. Create a self-signed certificate
        System.out.printf("Creating a self-signed certificate (%s)...%n", keyAlgorithm);
        X509Certificate certificate = createSelfSignedCertificate(keyPair);
        System.out.println("Self-signed certificate created.");

        // 4. Export the private key and certificate to a PFX file
        System.out.printf("Exporting private key and certificate to %s...%n", getPrivateKeyPfxFile());
        exportToPfx(keyPair, certificate);
        System.out.println("Private key and certificate exported successfully.");

        // 5. Export the public key to a PEM file
        System.out.printf("Exporting public key to %s...%n", getPublicKeyPemFile());
        exportToPem(keyPair);
        System.out.println("Public key exported successfully.");

        System.out.printf("Password for PFX file %s %n", new String(PFX_PASSWORD));

        System.out.println("\n All operations completed!");
    }

    private static X509Certificate createSelfSignedCertificate(KeyPair keyPair) throws Exception {

        Instant now = Instant.now();
        Date validFrom = Date.from(now);
        Date validTo = Date.from(now.plus(365, ChronoUnit.DAYS));

        SubjectPublicKeyInfo subjectPublicKeyInfo = SubjectPublicKeyInfo.getInstance(keyPair.getPublic().getEncoded());

        X509v3CertificateBuilder certificateBuilder = new X509v3CertificateBuilder(
                getCertificateName(),
                BigInteger.valueOf(System.currentTimeMillis()), // Serial Number
                validFrom, // Not before
                validTo,  // Not after
                getCertificateName(), // Subject
                subjectPublicKeyInfo // Public Key
        );

        ContentSigner contentSigner = new JcaContentSignerBuilder(signatureAlgorithm)
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build(keyPair.getPrivate());

        return new JcaX509CertificateConverter()
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .getCertificate(certificateBuilder.build(contentSigner));
    }

    private static void exportToPfx(KeyPair keyPair, X509Certificate certificate) throws Exception {

        KeyStore keyStore = KeyStore.getInstance("PKCS12", BouncyCastleProvider.PROVIDER_NAME);
        keyStore.load(null, null);

        keyStore.setKeyEntry(
                "[CompanyName]", // Alias for the key
                keyPair.getPrivate(),
                PFX_PASSWORD, // Password to protect the key
                new X509Certificate[] {certificate} // certificate chain
        );

        try (FileOutputStream fos = new FileOutputStream(getPrivateKeyPfxFile())){
            keyStore.store(fos, PFX_PASSWORD); // Password to protect the entire keystore
        }
    }

    private static void exportToPem(KeyPair keyPair) throws IOException {

        try (JcaPEMWriter pemWriter = new JcaPEMWriter(new FileWriter(getPublicKeyPemFile()))){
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
            System.out.println("Algorithm must be EC or RSA.");
            System.exit(3);
        }

        switch (algorithm.toUpperCase()) {
            case "EC":
                keyAlgorithm = "EC";
                keySize = 256;
                signatureAlgorithm = "SHA256withECDSA";
                break;
            case "RSA":
                keyAlgorithm = "RSA";
                keySize = 2048;
                signatureAlgorithm = "SHA256withRSA";
                break;
            default:
                System.out.printf("Unsupported algorithm '%s'. Choose EC or RSA. %n", algorithm);
                System.exit(3);
        }
    }

    private static String getPrivateKeyPfxFile() {
        return appName + "_private_key.pfx";
    }

    private static String getPublicKeyPemFile() {
        return appName + "_public_key.pem";
    }

    private static X500Name getCertificateName() {
        return new X500Name("CN=" + appName);
    }

}
