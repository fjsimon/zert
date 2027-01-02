package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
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
import java.util.Arrays;
import java.util.Base64;
import java.util.stream.Stream;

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

    @Test
    void defaultsToEcWhenAlgorithmOmitted() throws Exception {
        CommandTestSupport.Generated generated = CommandTestSupport.generate(directory, "app");

        KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(store);
        assertEquals("[CompanyName]", alias);
        X509Certificate certificate = CommandTestSupport.certificate(store, alias);
        assertEquals("CN=app", certificate.getSubjectX500Principal().getName());
        assertEquals("EC", certificate.getPublicKey().getAlgorithm());
        assertEquals("SHA256withECDSA", certificate.getSigAlgName());
        certificate.verify(certificate.getPublicKey(), new BouncyCastleProvider());
        String pem = new String(Files.readAllBytes(generated.pem), StandardCharsets.UTF_8).trim();
        assertTrue(pem.startsWith("-----BEGIN PUBLIC KEY-----"));
        assertTrue(pem.endsWith("-----END PUBLIC KEY-----"));
    }

    @ParameterizedTest
    @CsvSource({"ec, EC, SHA256withECDSA", "rSa, RSA, SHA256withRSA"})
    void acceptsAlgorithmCaseInsensitively(String algorithm, String expectedAlgorithm,
                                           String expectedSignatureAlgorithm) throws Exception {
        CommandTestSupport.Generated generated = CommandTestSupport.generate(directory, "app", algorithm);

        KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(store);
        X509Certificate certificate = CommandTestSupport.certificate(store, alias);
        assertEquals(expectedAlgorithm, certificate.getPublicKey().getAlgorithm());
        assertEquals(expectedAlgorithm, CommandTestSupport.privateKey(store, alias, generated.password).getAlgorithm());
        assertEquals(expectedSignatureAlgorithm, certificate.getSigAlgName());
    }

    @Test
    void rejectsInvalidArgumentCounts() throws Exception {
        CommandTestSupport.Result none = CommandTestSupport.run(directory, "", GenKeys.class.getName());
        assertEquals(1, none.exitCode, none.output);
        assertTrue(none.output.contains("Usage: GenKeys <app-name> [EC|RSA]"), none.output);

        CommandTestSupport.Result tooMany = CommandTestSupport.run(directory, "",
                GenKeys.class.getName(), "app", "EC", "extra");
        assertEquals(1, tooMany.exitCode, tooMany.output);
        assertTrue(tooMany.output.contains("Usage: GenKeys <app-name> [EC|RSA]"), tooMany.output);

        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void rejectsBlankApplicationName() throws Exception {
        CommandTestSupport.Result result = CommandTestSupport.run(directory, "", GenKeys.class.getName(), "   ");

        assertEquals(2, result.exitCode, result.output);
        assertTrue(result.output.contains("Please provide 1 non-empty argument"), result.output);
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"DSA", "EC256"})
    void rejectsUnsupportedAlgorithm(String algorithm) throws Exception {
        CommandTestSupport.Result result = CommandTestSupport.run(directory, "",
                GenKeys.class.getName(), "app", algorithm);

        assertEquals(3, result.exitCode, result.output);
        assertTrue(result.output.contains("Unsupported algorithm '" + algorithm + "'"), result.output);
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void generatesDistinctPasswordsAndKeysPerRun() throws Exception {
        CommandTestSupport.Generated first = CommandTestSupport.generate(directory, "first");
        CommandTestSupport.Generated second = CommandTestSupport.generate(directory, "second");

        assertEquals(32, Base64.getDecoder().decode(new String(first.password)).length);
        assertEquals(32, Base64.getDecoder().decode(new String(second.password)).length);
        assertFalse(Arrays.equals(first.password, second.password));
        assertTrue(Files.exists(first.pfx));
        assertTrue(Files.exists(first.pem));
        assertTrue(Files.exists(second.pfx));
        assertTrue(Files.exists(second.pem));

        KeyStore firstStore = CommandTestSupport.load(first.pfx, first.password);
        KeyStore secondStore = CommandTestSupport.load(second.pfx, second.password);
        X509Certificate firstCertificate = CommandTestSupport.certificate(
                firstStore, CommandTestSupport.onlyAlias(firstStore));
        X509Certificate secondCertificate = CommandTestSupport.certificate(
                secondStore, CommandTestSupport.onlyAlias(secondStore));
        assertEquals("CN=first", firstCertificate.getSubjectX500Principal().getName());
        assertEquals("CN=second", secondCertificate.getSubjectX500Principal().getName());
        assertFalse(Arrays.equals(firstCertificate.getPublicKey().getEncoded(),
                secondCertificate.getPublicKey().getEncoded()));
    }
}