package com.exempla.krypto.arkanum;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Base64;
import java.util.Enumeration;

/**
 * Application-level post-quantum signing.
 *
 * The output of {@link GenPostQuantumKeys} is not usable for the WildFly/JSSE TLS
 * handshake. Use it instead to sign the payload exchanged between the two
 * applications. The peer verifies it with {@link VerifyPayload} and the
 * {@code <app>_public_key.pem} file.
 */
public class SignPayload {

    public static void main(String... args) throws Exception {

        if(args.length != 3) {
            System.out.println("Usage: SignPayload <private-key.pfx> <payload-file> <signature-file>");
            System.exit(1);
        }

        Path pfx = Paths.get(args[0]);
        Path payload = Paths.get(args[1]);
        Path signatureFile = Paths.get(args[2]);

        char[] password = readPassword();
        if(password == null) {
            throw new IllegalArgumentException("A PFX password is required.");
        }

        Provider provider = new BouncyCastleProvider();
        try {
            KeyStore store = KeyStore.getInstance("PKCS12", provider);
            try (InputStream inputStream = Files.newInputStream(pfx)) {
                store.load(inputStream, password);
            }

            String alias = onlyKeyAlias(store);
            PrivateKey privateKey = (PrivateKey) store.getKey(alias, password);
            X509Certificate certificate = (X509Certificate) store.getCertificate(alias);

            System.out.printf("Signing %s with %s...%n", payload, privateKey.getAlgorithm());
            Signature signer = Signature.getInstance(privateKey.getAlgorithm(), provider);
            signer.initSign(privateKey);
            signer.update(Files.readAllBytes(payload));
            byte[] signature = signer.sign();
            Files.write(signatureFile, Base64.getEncoder().encode(signature));

            System.out.printf("Signed by %s.%n", certificate.getSubjectX500Principal().getName());
            System.out.println("Signature written to " + signatureFile);
            System.out.println("All operations completed!");
        } finally {
            Arrays.fill(password, '\u0000');
        }
    }

    private static String onlyKeyAlias(KeyStore store) throws GeneralSecurityException {

        Enumeration<String> aliases = store.aliases();
        if(!aliases.hasMoreElements()) {
            throw new IllegalArgumentException("The PFX does not contain a private key.");
        }
        String alias = aliases.nextElement();
        if(aliases.hasMoreElements() || !store.isKeyEntry(alias)) {
            throw new IllegalArgumentException("The PFX must contain exactly one private key entry.");
        }
        return alias;
    }

    private static char[] readPassword() throws IOException {

        Console console = System.console();
        if(console != null) {
            return console.readPassword("PFX password: ");
        }
        System.out.print("PFX password: ");
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line = input.readLine();
        return line == null ? null : line.toCharArray();
    }
}
