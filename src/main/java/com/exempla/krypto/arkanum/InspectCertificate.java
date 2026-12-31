package com.exempla.krypto.arkanum;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.openssl.PEMParser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

public class InspectCertificate {

    public static void main(String... args) throws Exception {
        if(args.length > 1) {
            System.out.println("Usage: InspectCertificate [certificate.pem]");
            System.exit(1);
        }

        String filename;
        if(args.length == 1) {
            filename = args[0];
        } else {
            Console console = System.console();
            if(console != null) {
                filename = console.readLine("Certificate PEM file: ");
            } else {
                System.err.print("Certificate PEM file: ");
                filename = new BufferedReader(new InputStreamReader(System.in)).readLine();
            }
        }
        if(filename == null || filename.trim().isEmpty()) {
            throw new IllegalArgumentException("A certificate PEM filename is required.");
        }

        try(Reader reader = Files.newBufferedReader(Paths.get(filename.trim()), StandardCharsets.US_ASCII);
            PEMParser parser = new PEMParser(reader)) {

            Object object = parser.readObject();
            if(!(object instanceof X509CertificateHolder)) {
                throw new IllegalArgumentException("The file does not contain a PEM X.509 certificate.");
            }

            byte[] encoded = ((X509CertificateHolder) object).getEncoded();
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(encoded));
            System.out.println(certificate);
        }
    }
}
