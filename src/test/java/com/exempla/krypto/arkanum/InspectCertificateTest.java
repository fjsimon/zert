package com.exempla.krypto.arkanum;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.*;

class InspectCertificateTest {

    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"EC", "RSA"})
    void printsDetailsRenewed(String algorithm) throws Exception {
        // given
        CommandTestSupport.Generated generated = CommandTestSupport.generate(directory, "app", algorithm);
        CommandTestSupport.Result renewal = CommandTestSupport.run(directory, "app_private_key.pfx\n" +
                new String(generated.password) + "\n", RenewCertificate.class.getName());
        assertEquals(0, renewal.exitCode, renewal.output);
        KeyStore store = CommandTestSupport.load(directory.resolve("app_private_key_renewed.pfx"), generated.password);
        X509Certificate renewed = CommandTestSupport.certificate(store, CommandTestSupport.onlyAlias(store));
        X509Certificate javaCertificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(renewed.getEncoded()));

        // when
        CommandTestSupport.Result result = CommandTestSupport.run(directory, "",
                InspectCertificate.class.getName(), "app_private_key_renewed.pem");

        // then
        assertEquals(0, result.exitCode, result.output);
        assertTrue(result.output.contains("CN=app"), result.output);
        assertTrue(result.output.contains("Version:"), result.output);
        assertTrue(result.output.contains("SerialNumber:"), result.output);
        assertTrue(result.output.contains("Issuer:"), result.output);
        assertTrue(result.output.contains("Subject:"), result.output);
        assertTrue(result.output.contains("Validity:"), result.output);
        assertTrue(result.output.contains("Signature Algorithm:"), result.output);
        assertTrue(result.output.contains(algorithm), result.output);
        assertEquals(javaCertificate.toString().trim(), result.output.trim());
        assertFalse(result.output.contains("-----BEGIN CERTIFICATE-----"), result.output);
        assertFalse(result.output.contains("Certificate PEM file:"), result.output);
    }
}