package com.dmsBackend.license.tools;

import java.io.File;
import java.io.FileOutputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

/**
 * RUN ONLY ONCE. Generate new RSA keypair for license system.
 *
 * Output files:
 *  - private.pem  → KEEP SECRET (license server only)
 *  - public.pem   → Embed in product (application.properties)
 *
 * Safe locations for private.pem:
 *  1. C:\DMS-KEYS-PRIVATE\private.pem        (dev machine)
 *  2. Password manager (Base64 note)
 *  3. Encrypted USB / cloud backup
 */
public class KeyPairGeneratorTool {

    // ⬇️ CHANGE THIS if you want a different location
    private static final String OUTPUT_DIR = "C:/DMS-KEYS-PRIVATE";

    public static void main(String[] args) throws Exception {
        File dir = new File(OUTPUT_DIR);
        if (!dir.exists()) {
            boolean ok = dir.mkdirs();
            if (!ok) throw new RuntimeException("Cannot create dir: " + OUTPUT_DIR);
        }

        System.out.println("\n🔐 Generating RSA-2048 keypair...");
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        File privFile = new File(dir, "private.pem");
        File pubFile  = new File(dir, "public.pem");

        try (FileOutputStream f = new FileOutputStream(privFile)) {
            f.write(kp.getPrivate().getEncoded());
        }
        try (FileOutputStream f = new FileOutputStream(pubFile)) {
            f.write(kp.getPublic().getEncoded());
        }

        String privB64 = Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded());
        String pubB64  = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());

        System.out.println("\n╔══════════════════════════════════════════════════════╗");
        System.out.println("║  PRIVATE KEY (Base64) — SAVE 3 COPIES, THEN DELETE   ║");
        System.out.println("║  This is used ONLY by license server.                ║");
        System.out.println("║  DO NOT put in application.properties.               ║");
        System.out.println("╚══════════════════════════════════════════════════════╝");
        System.out.println(privB64);

        System.out.println("\n╔══════════════════════════════════════════════════════╗");
        System.out.println("║  PUBLIC KEY (Base64) — PASTE INTO PROPERTIES         ║");
        System.out.println("║  application.properties → dms.license.public-key=... ║");
        System.out.println("╚══════════════════════════════════════════════════════╝");
        System.out.println(pubB64);

        System.out.println("\n📁 Files saved at: " + dir.getAbsolutePath());
        System.out.println("   → private.pem  (KEEP SECRET)");
        System.out.println("   → public.pem   (safe to share)");
        System.out.println("\n⚠️  NEXT STEPS:");
        System.out.println("   1. Copy private.pem Base64 into password manager");
        System.out.println("   2. Copy private.pem file to encrypted USB backup");
        System.out.println("   3. Paste public key into application-config.properties");
        System.out.println("   4. DELETE KeyPairGeneratorTool.java from project (after backup)\n");
    }
}