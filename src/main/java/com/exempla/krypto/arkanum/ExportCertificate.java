package com.exempla.krypto.arkanum;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.Provider;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Enumeration;

/**
 * Exports the self-signed certificate from a PFX to a PEM file.
 *
 * Unlike the {@code <app>_public_key.pem} produced by {@link GenPostQuantumKeys}
 * (which only contains the public key), this PEM holds the X.509 certificate and
 * can be consumed by {@code keytool -importcert -rfc} or by
 * {@code keytool -exportcert}.
 */
public class ExportCertificate {

    public static void main(String... args) throws Exception {

        if(args.length != 2) {
            System.out.println("Usage: ExportCertificate <private-key.pfx> <certificate.pem>");
            System.exit(1);
        }

        Path pfx = Paths.get(args[0]);
        Path certificateFile = Paths.get(args[1]);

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
            X509Certificate certificate = (X509Certificate) store.getCertificate(alias);

            System.out.printf("Exporting certificate %s...%n", certificate.getSubjectX500Principal().getName());
            try (Writer writer = new OutputStreamWriter(Files.newOutputStream(certificateFile), StandardCharsets.US_ASCII);
                 JcaPEMWriter pemWriter = new JcaPEMWriter(writer)) {
                pemWriter.writeObject(certificate);
            }

            System.out.println("Certificate exported to " + certificateFile);
            System.out.println("Import it with: keytool -importcert -rfc -alias <alias> -file " + certificateFile);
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
