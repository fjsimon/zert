package com.exempla.krypto.arkanum;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.crypto.kems.MLKEMExtractor;
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8DecryptorProviderBuilder;
import org.bouncycastle.operator.InputDecryptorProvider;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.PrivateKey;
import java.security.Provider;
import java.util.Arrays;

/**
 * Application-level post-quantum decryption.
 *
 * <p>Decrypts a payload that a peer encrypted with this application's ML-KEM
 * public key. The private key file produced by {@link GenEncryptionKeys} is
 * password-protected; a tampered ciphertext fails AES-GCM authentication and is
 * reported as {@code Decryption FAILED}.</p>
 */
public class DecryptMessage {

    public static void main(String... args) throws Exception {

        if(args.length != 3) {
            System.out.println("Usage: DecryptMessage <private-key.pem> <ciphertext-file> <plaintext-file>");
            System.exit(1);
        }

        Path keyFile = Paths.get(args[0]);
        Path ciphertextFile = Paths.get(args[1]);
        Path plaintextFile = Paths.get(args[2]);

        Provider provider = new BouncyCastleProvider();
        PrivateKey privateKey = readPrivateKey(keyFile, provider);
        KemMessage.Envelope envelope = KemMessage.read(ciphertextFile);

        if(!privateKey.getAlgorithm().equalsIgnoreCase(envelope.algorithm)) {
            System.out.printf("Decryption FAILED: the message was encrypted for %s but the private key is %s.%n",
                    envelope.algorithm, privateKey.getAlgorithm());
            System.exit(2);
        }

        System.out.printf("Decrypting %s with %s...%n", ciphertextFile, privateKey.getAlgorithm());

        MLKEMPrivateKeyParameters kemKey = (MLKEMPrivateKeyParameters) PrivateKeyFactory.createKey(privateKey.getEncoded());
        byte[] secret = new MLKEMExtractor(kemKey).extractSecret(envelope.encapsulation);

        byte[] plaintext;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", provider);
            cipher.init(Cipher.DECRYPT_MODE, KemMessage.deriveKey(secret, envelope.salt),
                    new GCMParameterSpec(KemMessage.GCM_TAG_BITS, envelope.iv));
            plaintext = cipher.doFinal(envelope.ciphertext);
        } catch (AEADBadTagException e) {
            System.out.println("Decryption FAILED: the ciphertext was modified or the wrong key was used.");
            System.exit(2);
            return;
        } finally {
            Arrays.fill(secret, (byte) 0);
        }

        Files.write(plaintextFile, plaintext);
        System.out.println("Plaintext written to " + plaintextFile);
        System.out.println("All operations completed!");
    }

    private static PrivateKey readPrivateKey(Path file, Provider provider) throws Exception {

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.US_ASCII);
             PEMParser parser = new PEMParser(reader)) {

            Object object = parser.readObject();
            if(object instanceof PKCS8EncryptedPrivateKeyInfo) {
                char[] password = readPassword();
                if(password == null) {
                    throw new IllegalArgumentException("A private key password is required.");
                }
                try {
                    InputDecryptorProvider decryptor = new JceOpenSSLPKCS8DecryptorProviderBuilder()
                            .setProvider(provider)
                            .build(password);
                    PrivateKeyInfo info = ((PKCS8EncryptedPrivateKeyInfo) object).decryptPrivateKeyInfo(decryptor);
                    return new JcaPEMKeyConverter().setProvider(provider).getPrivateKey(info);
                } finally {
                    Arrays.fill(password, '\u0000');
                }
            }
            if(object instanceof PrivateKeyInfo) {
                return new JcaPEMKeyConverter().setProvider(provider).getPrivateKey((PrivateKeyInfo) object);
            }
            throw new IllegalArgumentException("The file must contain a PEM private key.");
        }
    }

    private static char[] readPassword() throws IOException {

        Console console = System.console();
        if(console != null) {
            return console.readPassword("Private key password: ");
        }
        System.out.print("Private key password: ");
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line = input.readLine();
        return line == null ? null : line.toCharArray();
    }
}
