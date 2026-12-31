package com.exempla.krypto.arkanum;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RenewCertificateTest {

    private static final char[] FIXTURE_PASSWORD = "fixture-password".toCharArray();
    private static final BouncyCastleProvider PROVIDER = new BouncyCastleProvider();
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"EC", "RSA"})
    void renewWithSameKeySubjectAndPassword(String algorithm) throws Exception {

        //given
        CommandTestSupport.Generated generated = CommandTestSupport.generate(directory, "my app", algorithm);
        byte[] originalBytes = Files.readAllBytes(generated.pfx);
        byte[] pemBytes = Files.readAllBytes(generated.pem);
        KeyStore original = CommandTestSupport.load(generated.pfx, generated.password);
        String alias = CommandTestSupport.onlyAlias(original);
        X509Certificate oldCert = CommandTestSupport.certificate(original, alias);

        //when
        Instant before = Instant.now();
        CommandTestSupport.Result result = renew(generated.pfx.getFileName().toString(), new String(generated.password));
        Instant after = Instant.now();

        //then
        assertEquals(0, result.exitCode, result.output);
    }

    private CommandTestSupport.Result renew(String filename, String password) throws Exception {
        return CommandTestSupport.run(directory, filename + "\n" + password + "\n", RenewCertificate.class.getName());
    }
}