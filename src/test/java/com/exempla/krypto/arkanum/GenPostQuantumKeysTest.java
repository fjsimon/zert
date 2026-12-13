package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;


class GenPostQuantumKeysTest {

    private static final BouncyCastleProvider PROVIDER = new BouncyCastleProvider();

    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({
            "ML-DSA-44, ML-DSA-44, 2.16.840.1.101.3.4.3.17, ML-DSA-44",
            "ML-DSA-65, ML-DSA-65, 2.16.840.1.101.3.4.3.18, ML-DSA-65",
            "ML-DSA-87, ML-DSA-87, 2.16.840.1.101.3.4.3.19, ML-DSA-87",
            "SLH-DSA-SHA2-128s, SLH-DSA-SHA2-128S, 2.16.840.1.101.3.4.3.20, SLH-DSA-SHA2-128s",
            "SLH-DSA-SHA2-128f, SLH-DSA-SHA2-128F, 2.16.840.1.101.3.4.3.21, SLH-DSA-SHA2-128f"
    })
    void generatePfxAndPem(String algorithm, String keyAlgorithm,
                           String signatureOid, String signatureAlgorithm) throws Exception {

        Instant before = Instant.now();
        CommandTestSupport.Generated generated = CommandTestSupport.generate(
                directory, GenPostQuantumKeys.class, "app", algorithm);
        Instant after = Instant.now();

        assertEquals(32, Base64.getDecoder().decode(new String(generated.password)).length);
        KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(store);
        X509Certificate certificate = CommandTestSupport.certificate(store, alias);
        assertEquals("CN=app", certificate.getSubjectX500Principal().getName());
        assertEquals(certificate.getSubjectX500Principal(), certificate.getIssuerX500Principal());
        assertEquals(keyAlgorithm, CommandTestSupport.privateKey(store, alias, generated.password).getAlgorithm());
        assertEquals(keyAlgorithm, certificate.getPublicKey().getAlgorithm());
        assertEquals(signatureOid, certificate.getSigAlgOID());

        certificate.verify(certificate.getPublicKey(), PROVIDER);
        Signature signer = Signature.getInstance(signatureAlgorithm, PROVIDER);
        signer.initSign(CommandTestSupport.privateKey(store, alias, generated.password));
        signer.update(new byte[] {1, 2, 3});
        byte[] signature = signer.sign();
        signer.initVerify(certificate.getPublicKey());
        signer.update(new byte[] {1, 2, 3});
        assertTrue(signer.verify(signature));
        assertEquals(Duration.ofDays(365),
                Duration.between(certificate.getNotBefore().toInstant(), certificate.getNotAfter().toInstant()));
        assertFalse(certificate.getNotBefore().toInstant().isBefore(before.minusSeconds(1)));
        assertFalse(certificate.getNotBefore().toInstant().isAfter(after));

        try (Reader reader = Files.newBufferedReader(generated.pem); PEMParser pemParser = new PEMParser(reader)) {
            PublicKey pemKey = new JcaPEMKeyConverter().setProvider(PROVIDER)
                    .getPublicKey((SubjectPublicKeyInfo) pemParser.readObject());
            assertArrayEquals(certificate.getPublicKey().getEncoded(), pemKey.getEncoded());
            assertNull(pemParser.readObject());
        }

        assertThrows(Exception.class, () -> CommandTestSupport.load(generated.pfx, "wrong".toCharArray()));
    }

    @Test
    void defaultsToMlDsa65() throws Exception {

        CommandTestSupport.Generated generated = CommandTestSupport.generate(
                directory, GenPostQuantumKeys.class, "app");

        KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(store);
        X509Certificate certificate = CommandTestSupport.certificate(store, alias);
        assertEquals("ML-DSA-65", certificate.getPublicKey().getAlgorithm());
        assertEquals("2.16.840.1.101.3.4.3.18", certificate.getSigAlgOID());
    }
}
