package com.exempla.krypto.arkanum;

import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.*;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Date;
import java.util.Enumeration;
import java.util.Locale;

public class RenewCertificate {

    public static void main(String... args) throws Exception{

        if(args.length != 0)  {
            System.err.println("Usage: RenewCertificate");
            System.exit(1);
        }

        // 1. Prompt for the existing PFX file and password
        Console console = System.console();
        BufferedReader input = console == null ? new BufferedReader(new InputStreamReader(System.in)) : null;
        String filename;
        char[] password;
        if(console != null) {
            filename = console.readLine("PFX file: ");
            password = console.readPassword("PFX password: ");
        } else {
            System.out.print("PFX file: ");
            filename = input.readLine();
            System.out.print("PFX password: ");
            String passwordLine = input.readLine();
            System.out.println();
            password = passwordLine == null ? null : passwordLine.toCharArray();
        }

        if(filename == null || filename.trim().isEmpty() || password == null) {
            throw new IllegalArgumentException("A PFX filename and password are required.");
        }

        try {
            Path source = Paths.get(filename.trim());
            Path output = outputPath(source, ".pfx");
            Path certificateOutput = outputPath(source, ".pem");
            Provider provider = new BouncyCastleProvider();

            // 2. Load existing private key and certificate.
            System.out.printf("Loading private key and certificate from %s...%n", source);
            KeyStore original = KeyStore.getInstance("PKCS12", provider);
            try (InputStream stream = Files.newInputStream(source)){
                original.load(stream, password);
            }

            Enumeration<String> aliases = original.aliases();
            if(!aliases.hasMoreElements()) {
                throw new IllegalArgumentException("The PFX does not contain a private key.");
            }
            String alias = aliases.nextElement();
            if(aliases.hasMoreElements() || !original.isKeyEntry(alias)) {
                throw new IllegalArgumentException("The PFX must contain exactly one private key entry.");
            }

            Key key = original.getKey(alias, password);
            Certificate cert = original.getCertificate(alias);
            if(!(key instanceof PrivateKey) || !(cert instanceof X509Certificate)) {
                throw new IllegalArgumentException("The PFX must contain a private key and X.509 certificate.");
            }

            X509Certificate oldCertificate = (X509Certificate) cert;
            System.out.println("Private key and certificate loaded successfully.");

            // 3. Validate that the certificate can be renewed
            System.out.println("Validating the existing certificate...");
            if(!oldCertificate.getSubjectX500Principal().equals(oldCertificate.getIssuerX500Principal())) {
                throw new IllegalArgumentException("Only self-signed certificates can be renewed.");
            }
            oldCertificate.verify(oldCertificate.getPublicKey(), provider);
            if((oldCertificate.getCriticalExtensionOIDs() != null &&
                    !oldCertificate.getCriticalExtensionOIDs().isEmpty()) ||
                    (oldCertificate.getNonCriticalExtensionOIDs() != null &&
                    !oldCertificate.getNonCriticalExtensionOIDs().isEmpty())) {
                throw new IllegalArgumentException("Certificates with extensions are not supported.");
            }

            String signatureAlgorith;
            switch(key.getAlgorithm().toUpperCase(Locale.ROOT)) {
                case "EC":
                    signatureAlgorith = "SHA256withECDSA";
                    break;
                case "RSA":
                    signatureAlgorith = "SHA256withRSA";
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported private key algorith: " + key.getAlgorithm());
            }

            System.out.println("Existing certificate validated successfully.");

            // 4. Create a self-signed certificate using the existing key
            System.out.printf("Creating a self-signed certificate (%s)...%n", key.getAlgorithm());
            Instant now = Instant.now();
            BigInteger serial = new BigInteger(159, new SecureRandom()).add(BigInteger.ONE);
            JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                    oldCertificate.getSubjectX500Principal(),
                    serial,
                    Date.from(now),
                    Date.from(now.plus(365, ChronoUnit.DAYS)),
                    oldCertificate.getSubjectX500Principal(),
                    oldCertificate.getPublicKey()
            );
            ContentSigner signer = new JcaContentSignerBuilder(signatureAlgorith)
                    .setProvider(provider)
                    .build((PrivateKey) key);
            X509Certificate renewed = new JcaX509CertificateConverter()
                    .setProvider(provider)
                    .getCertificate(builder.build(signer));
            renewed.verify(oldCertificate.getPublicKey(), provider);
            System.out.println("Self-signed certificate created.");

            // 5. Export the existing private key and new certificate
            System.out.printf("Exporting private key and certificate to %s...%n", output);
            System.out.printf("Exporting certificate to %s...%n", certificateOutput);
            KeyStore result = KeyStore.getInstance("PKCS12", provider);
            result.load(null, null);
            result.setKeyEntry(alias, key, password, new Certificate[]{renewed});
            exportFiles(result, password, renewed, output, certificateOutput);
            System.out.println("Renewed PFX written to " + output);
            System.out.println("Private key and certificate exported successfully.");
            System.out.println("Certificate exported successfully.");
            System.out.println("All operations completed!");
        } finally {
            Arrays.fill(password, '\u0000');
        }
    }

    private static void exportFiles(KeyStore store, char[] password, X509Certificate certificate,
                                    Path pfx, Path pem) throws IOException, GeneralSecurityException {

        boolean pfxCreated = false;
        boolean pemCreated = false;
        try {
            try (OutputStream pfxStream = Files.newOutputStream(pfx, StandardOpenOption.CREATE_NEW)){
                pfxCreated = true;
                try (OutputStream pemStream = Files.newOutputStream(pem, StandardOpenOption.CREATE_NEW)){
                    pemCreated = true;
                    store.store(pfxStream, password);
                    try(JcaPEMWriter writer = new JcaPEMWriter(new OutputStreamWriter(pemStream, StandardCharsets.US_ASCII))) {
                        writer.writeObject(certificate);
                    }
                }
            }
        } catch (IOException | GeneralSecurityException | RuntimeException failure) {
            if(pemCreated) {
                deleteOutput(pem, failure);
            }
            if(pfxCreated) {
                deleteOutput(pfx, failure);
            }
            throw failure;
        }
    }

    private static void deleteOutput(Path path, Exception failure) {

        try {
            Files.deleteIfExists(path);
        } catch (IOException cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    private static Path outputPath(Path source, String outputExtension) {

        String name = source.getFileName().toString();
        int extension = name.toLowerCase(Locale.ROOT).endsWith(".pfx") ? name.length() - 4 : name.length();
        return source.resolveSibling(name.substring(0, extension) + "_renewed" + outputExtension);
    }
}
