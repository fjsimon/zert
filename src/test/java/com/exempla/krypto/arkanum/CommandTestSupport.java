package com.exempla.krypto.arkanum;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

public class CommandTestSupport {

    private static final Pattern PASSWORD = Pattern.compile("Password for PFX file\\s+(\\S+)");
    private static final Pattern ENCRYPTION_PASSWORD = Pattern.compile("Password for private key file\\s+(\\S+)");
    private static final BouncyCastleProvider PROVIDER = new BouncyCastleProvider();

    static Result run(Path directory, String input, String className, String... args) throws Exception {
        String[] command = new String[4 + args.length];
        command[0] = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        command[1] = "-cp";
        command[2] = System.getProperty("surefire.test.class.path");
        command[3] = className;
        System.arraycopy(args, 0, command, 4, args.length);
        Process process = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .start();

        try {
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(input.getBytes(StandardCharsets.UTF_8));
            }
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "Command timed out: " + className);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream stdout = process.getInputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = stdout.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
            }
            return new Result(process.exitValue(), new String(output.toByteArray(), StandardCharsets.UTF_8));

        } finally {
            if(process.isAlive()) {
                process.destroyForcibly();
                process.waitFor();
            }
        }
    }

    static Generated generate(Path directory, String name, String... algorithm) throws Exception {
        return generate(directory, GenKeys.class, name, algorithm);
    }

    static Generated generate(Path directory, Class<?> program, String name, String... algorithm) throws Exception {
        String[] args = new String[1 + algorithm.length];
        args[0] = name;
        System.arraycopy(algorithm, 0, args, 1, algorithm.length);
        Result result = run(directory, "", program.getName(), args);
        assertEquals(0, result.exitCode, result.output);
        Matcher matcher = PASSWORD.matcher(result.output);
        assertTrue(matcher.find(), result.output);
        return new Generated(directory.resolve(name + "_private_key.pfx"),
                directory.resolve(name + "_public_key.pem"), matcher.group(1).toCharArray());
    }

    static EncryptionKeys generateEncryption(Path directory, String name, String... algorithm) throws Exception {
        String[] args = new String[1 + algorithm.length];
        args[0] = name;
        System.arraycopy(algorithm, 0, args, 1, algorithm.length);
        Result result = run(directory, "", GenEncryptionKeys.class.getName(), args);
        assertEquals(0, result.exitCode, result.output);
        Matcher matcher = ENCRYPTION_PASSWORD.matcher(result.output);
        assertTrue(matcher.find(), result.output);
        return new EncryptionKeys(directory.resolve(name + "_encryption_private_key.pem"),
                directory.resolve(name + "_encryption_public_key.pem"), matcher.group(1).toCharArray());
    }

    static KeyStore load(Path pfx, char[] password) throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12", PROVIDER);
        try (InputStream inputStream = Files.newInputStream(pfx)){
            store.load(inputStream, password);
        }
        return store;
    }

    static String onlyAlias(KeyStore store) throws Exception {
        assertEquals(1, store.size());
        String alias = store.aliases().nextElement();
        assertTrue(store.isKeyEntry(alias));
        return alias;
    }

    static X509Certificate certificate(KeyStore store, String alias) throws Exception {
        return (X509Certificate) store.getCertificate(alias);
    }

    static PrivateKey privateKey(KeyStore store, String alias, char[] password) throws Exception {
        return (PrivateKey) store.getKey(alias, password);
    }

    static class Generated {
        final Path pfx;
        final Path pem;
        final char[] password;

        Generated(Path pfx, Path pem, char[] password){
            this.pfx = pfx;
            this.pem = pem;
            this.password = password;
        }
    }

    static class EncryptionKeys {
        final Path privateKey;
        final Path publicKey;
        final char[] password;

        EncryptionKeys(Path privateKey, Path publicKey, char[] password) {
            this.privateKey = privateKey;
            this.publicKey = publicKey;
            this.password = password;
        }
    }

    static class Result {

        final int exitCode;
        final String output;

        Result(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
