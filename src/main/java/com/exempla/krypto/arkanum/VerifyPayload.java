package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;

/**
 * Application-level post-quantum signature verification.
 *
 * Accepts either the {@code <app>_public_key.pem} produced by
 * {@link GenPostQuantumKeys} or a PEM X.509 certificate (see
 * {@link ExportCertificate}). This runs in the peer application, which only
 * needs the public material.
 */
public class VerifyPayload {

    public static void main(String... args) throws Exception {

        if(args.length != 3) {
            System.out.println("Usage: VerifyPayload <public-key.pem|certificate.pem> <payload-file> <signature-file>");
            System.exit(1);
        }

        Path keyFile = Paths.get(args[0]);
        Path payload = Paths.get(args[1]);
        Path signatureFile = Paths.get(args[2]);

        Provider provider = new BouncyCastleProvider();
        PublicKey publicKey = readPublicKey(keyFile, provider);
        byte[] signature = Base64.getDecoder().decode(Files.readAllBytes(signatureFile));

        System.out.printf("Verifying %s with %s...%n", payload, publicKey.getAlgorithm());
        Signature verifier = Signature.getInstance(publicKey.getAlgorithm(), provider);
        verifier.initVerify(publicKey);
        verifier.update(Files.readAllBytes(payload));

        if(verifier.verify(signature)) {
            System.out.println("Signature VERIFIED.");
            System.out.println("All operations completed!");
        } else {
            System.out.println("Signature INVALID.");
            System.exit(2);
        }
    }

    private static PublicKey readPublicKey(Path file, Provider provider) throws Exception {

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.US_ASCII);
             PEMParser parser = new PEMParser(reader)) {

            Object object = parser.readObject();
            if(object instanceof SubjectPublicKeyInfo) {
                return new JcaPEMKeyConverter().setProvider(provider)
                        .getPublicKey((SubjectPublicKeyInfo) object);
            }
            if(object instanceof X509CertificateHolder) {
                return new JcaX509CertificateConverter().setProvider(provider)
                        .getCertificate((X509CertificateHolder) object).getPublicKey();
            }
            throw new IllegalArgumentException("The file must contain a PEM public key or X.509 certificate.");
        }
    }
}
