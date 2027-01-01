package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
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
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;


class GenKeysTest {

    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({"EC, SHA256withECDSA", "RSA, SHA256withRSA"})
    void generatePfxAndPem(String algorithm, String signatureAlgorithm) throws Exception {

        //given

        //when
        Instant before = Instant.now();
        CommandTestSupport.Generated generated = CommandTestSupport.generate(directory, "app", algorithm);
        Instant after = Instant.now();

        //then
        assertEquals(32, Base64.getDecoder().decode(new String(generated.password)).length);
        KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(store);
        X509Certificate certificate = CommandTestSupport.certificate(store, alias);
        assertEquals("CN=app", certificate.getSubjectX500Principal().getName());
        assertEquals(certificate.getSubjectX500Principal(), certificate.getIssuerX500Principal());
        assertEquals(algorithm, CommandTestSupport.privateKey(store, alias, generated.password).getAlgorithm());
        assertEquals(algorithm, certificate.getPublicKey().getAlgorithm());
        assertEquals(signatureAlgorithm, certificate.getSigAlgName());

        certificate.verify(certificate.getPublicKey(), new BouncyCastleProvider());
        Signature signer = Signature.getInstance(signatureAlgorithm);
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
        if("EC".equals(algorithm)) {
            assertEquals(256, ((ECKey) certificate.getPublicKey()).getParams().getCurve().getField().getFieldSize());
        } else {
            assertEquals(2048, ((RSAKey) certificate.getPublicKey()).getModulus().bitLength());
        }

        try (Reader reader = Files.newBufferedReader(generated.pem); PEMParser pemParser = new PEMParser(reader)) {
            PublicKey pemKey = new JcaPEMKeyConverter().setProvider(new BouncyCastleProvider())
                    .getPublicKey((SubjectPublicKeyInfo) pemParser.readObject());
            assertArrayEquals(certificate.getPublicKey().getEncoded(), pemKey.getEncoded());
            assertNull(pemParser.readObject());
        }

        assertThrows(Exception.class, () -> CommandTestSupport.load(generated.pfx, "wrong".toCharArray()));
    }
}