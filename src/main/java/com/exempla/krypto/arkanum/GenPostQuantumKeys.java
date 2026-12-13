package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jcajce.spec.MLDSAParameterSpec;
import org.bouncycastle.jcajce.spec.SLHDSAParameterSpec;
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
import java.security.spec.AlgorithmParameterSpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

public class GenPostQuantumKeys {

    private static final char[] PFX_PASSWORD = createPassword().toCharArray();
    private static String appName;
    private static String keyAlgorithm;
    private static AlgorithmParameterSpec keySpec;
    private static String signatureAlgorithm;

    public static void main(String... args) throws Exception {

        if(args.length < 1 || args.length > 2) {
            System.out.println("Usage: GenPostQuantumKeys <app-name> [ML-DSA-44|ML-DSA-65|ML-DSA-87|SLH-DSA-SHA2-128s|SLH-DSA-SHA2-128f]");
            System.exit(1);
        }

        if(args[0] == null || args[0].trim().isEmpty()) {
            System.out.println("Please provide 1 non-empty argument, the application name");
            System.exit(2);
        }

        appName = args[0];
        configureAlgorithm(args.length == 2 ? args[1] : "ML-DSA-65");

        Provider bcProvider = new BouncyCastleProvider();
        Security.addProvider(bcProvider);

        System.out.printf("Generating %s key pair ... %n", keyAlgorithm);
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(keyAlgorithm, bcProvider);
        keyPairGenerator.initialize(keySpec);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        System.out.println("Private key generated successfully.");

        System.out.printf("Creating a self-signed certificate (%s)...%n", keyAlgorithm);
        X509Certificate certificate = createSelfSignedCertificate(keyPair);
        System.out.println("Self-signed certificate created.");

        System.out.printf("Exporting private key and certificate to %s...%n", getPrivateKeyPfxFile());
        exportToPfx(keyPair, certificate);
        System.out.println("Private key and certificate exported successfully.");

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
                BigInteger.valueOf(System.currentTimeMillis()),
                validFrom,
                validTo,
                getCertificateName(),
                subjectPublicKeyInfo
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
                "[CompanyName]",
                keyPair.getPrivate(),
                PFX_PASSWORD,
                new X509Certificate[] {certificate}
        );

        try (FileOutputStream fos = new FileOutputStream(getPrivateKeyPfxFile())){
            keyStore.store(fos, PFX_PASSWORD);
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
            System.out.println("Algorithm must be ML-DSA or SLH-DSA.");
            System.exit(3);
        }

        switch (algorithm.toUpperCase()) {
            case "ML-DSA":
            case "ML-DSA-65":
                keyAlgorithm = "ML-DSA-65";
                keySpec = MLDSAParameterSpec.ml_dsa_65;
                signatureAlgorithm = "ML-DSA-65";
                break;
            case "ML-DSA-44":
                keyAlgorithm = "ML-DSA-44";
                keySpec = MLDSAParameterSpec.ml_dsa_44;
                signatureAlgorithm = "ML-DSA-44";
                break;
            case "ML-DSA-87":
                keyAlgorithm = "ML-DSA-87";
                keySpec = MLDSAParameterSpec.ml_dsa_87;
                signatureAlgorithm = "ML-DSA-87";
                break;
            case "SLH-DSA":
            case "SLH-DSA-SHA2-128S":
                keyAlgorithm = "SLH-DSA-SHA2-128s";
                keySpec = SLHDSAParameterSpec.slh_dsa_sha2_128s;
                signatureAlgorithm = "SLH-DSA-SHA2-128s";
                break;
            case "SLH-DSA-SHA2-128F":
                keyAlgorithm = "SLH-DSA-SHA2-128f";
                keySpec = SLHDSAParameterSpec.slh_dsa_sha2_128f;
                signatureAlgorithm = "SLH-DSA-SHA2-128f";
                break;
            default:
                System.out.printf("Unsupported algorithm '%s'. Choose ML-DSA-44, ML-DSA-65, ML-DSA-87, SLH-DSA-SHA2-128s or SLH-DSA-SHA2-128f. %n", algorithm);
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
