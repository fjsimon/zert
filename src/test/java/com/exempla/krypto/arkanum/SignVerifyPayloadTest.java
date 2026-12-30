package com.exempla.krypto.arkanum;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.*;


class SignVerifyPayloadTest {

    private static final BouncyCastleProvider PROVIDER = new BouncyCastleProvider();

    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"ML-DSA-44", "ML-DSA-65", "ML-DSA-87",
            "SLH-DSA-SHA2-128s", "SLH-DSA-SHA2-128f"})
    void signsAndVerifiesWithGeneratedKeys(String algorithm) throws Exception {

        CommandTestSupport.Generated generated = CommandTestSupport.generate(
                directory, GenPostQuantumKeys.class, "appA", algorithm);
        Path payload = writePayload("hello post-quantum world");
        Path signature = directory.resolve("payload.sig");

        CommandTestSupport.Result signed = sign(generated, payload, signature);
        assertEquals(0, signed.exitCode, signed.output);
        assertTrue(Files.exists(signature));

        CommandTestSupport.Result verified = verify(generated.pem, payload, signature);
        assertEquals(0, verified.exitCode, verified.output);
        assertTrue(verified.output.contains("VERIFIED"), verified.output);
    }

    @Test
    void detectsTamperedPayload() throws Exception {

        CommandTestSupport.Generated generated = CommandTestSupport.generate(
                directory, GenPostQuantumKeys.class, "appA");
        Path payload = writePayload("transfer 100 EUR");
        Path signature = directory.resolve("payload.sig");
        assertEquals(0, sign(generated, payload, signature).exitCode);

        Files.write(payload, "transfer 900 EUR".getBytes(StandardCharsets.UTF_8));

        CommandTestSupport.Result verified = verify(generated.pem, payload, signature);
        assertEquals(2, verified.exitCode, verified.output);
        assertTrue(verified.output.contains("INVALID"), verified.output);
    }

    @Test
    void exportsKeytoolCompatibleCertificate() throws Exception {

        CommandTestSupport.Generated generated = CommandTestSupport.generate(
                directory, GenPostQuantumKeys.class, "appA");
        Path certificatePem = directory.resolve("appA_certificate.pem");

        CommandTestSupport.Result exported = CommandTestSupport.run(directory,
                new String(generated.password) + System.lineSeparator(),
                ExportCertificate.class.getName(), generated.pfx.toString(), certificatePem.toString());
        assertEquals(0, exported.exitCode, exported.output);

        String pem = new String(Files.readAllBytes(certificatePem), StandardCharsets.US_ASCII);
        assertTrue(pem.startsWith("-----BEGIN CERTIFICATE-----"), pem);

        X509Certificate certificate = readCertificate(certificatePem);
        java.security.KeyStore store = CommandTestSupport.load(generated.pfx, generated.password);
        X509Certificate original = CommandTestSupport.certificate(store,
                CommandTestSupport.onlyAlias(store));
        assertArrayEquals(original.getEncoded(), certificate.getEncoded());

        Path payload = writePayload("signed payload");
        Path signature = directory.resolve("payload.sig");
        assertEquals(0, sign(generated, payload, signature).exitCode);
        assertEquals(0, verify(certificatePem, payload, signature).exitCode);
    }

    private Path writePayload(String content) throws Exception {

        Path payload = directory.resolve("payload.txt");
        Files.write(payload, content.getBytes(StandardCharsets.UTF_8));
        return payload;
    }

    private CommandTestSupport.Result sign(CommandTestSupport.Generated generated,
                                           Path payload, Path signature) throws Exception {

        return CommandTestSupport.run(directory,
                new String(generated.password) + System.lineSeparator(),
                SignPayload.class.getName(),
                generated.pfx.toString(), payload.toString(), signature.toString());
    }

    private CommandTestSupport.Result verify(Path publicKey, Path payload, Path signature) throws Exception {

        return CommandTestSupport.run(directory, "",
                VerifyPayload.class.getName(),
                publicKey.toString(), payload.toString(), signature.toString());
    }

    private X509Certificate readCertificate(Path file) throws Exception {

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.US_ASCII);
             PEMParser parser = new PEMParser(reader)) {
            Object object = parser.readObject();
            assertTrue(object instanceof X509CertificateHolder);
            return new JcaX509CertificateConverter().setProvider(PROVIDER)
                    .getCertificate((X509CertificateHolder) object);
        }
    }
}
