import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

class VerifySigning {
    static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isEmpty()) {
            System.out.println("MISSING: " + name);
            System.exit(1);
        }
        return value;
    }
    public static void main(String[] args) {
        String stage = "checking configuration";
        char[] store = null, password = null;
        byte[] bytes = null;
        try {
            String encoded = required("YT_KEYSTORE_B64");
            store = required("YT_STORE_PASSWORD").toCharArray();
            password = required("YT_KEY_PASSWORD").toCharArray();
            String alias = required("YT_KEY_ALIAS");
            String expected = required("YT_CERT_SHA256").replaceAll("[:\\s]", "").toLowerCase(Locale.ROOT);
            if (!expected.matches("[a-f0-9]{64}")) throw new IllegalArgumentException();
            System.out.println("PASS: all four repository secrets and fingerprint variable are present");
            stage = "Base64 decoding";
            bytes = Base64.getDecoder().decode(encoded.replaceAll("\\s", ""));
            System.out.println("PASS: Base64 decoded");
            stage = "opening PKCS12 keystore with store password";
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(bytes), store);
            System.out.println("PASS: keystore and store password");
            stage = "checking key alias and key password";
            Key key = ks.getKey(alias, password);
            if (!(key instanceof PrivateKey privateKey) || !ks.isKeyEntry(alias)) throw new GeneralSecurityException();
            X509Certificate cert = (X509Certificate) ks.getCertificate(alias);
            if (cert == null) throw new GeneralSecurityException();
            System.out.println("PASS: key alias and key password");
            stage = "certificate validity and SHA-256 fingerprint";
            cert.checkValidity();
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), actual.getBytes(StandardCharsets.US_ASCII))) throw new GeneralSecurityException();
            System.out.println("PASS: certificate validity and expected SHA-256 fingerprint");
            stage = "test signing and verifying a random challenge";
            byte[] challenge = new byte[32];
            new SecureRandom().nextBytes(challenge);
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initSign(privateKey);
            sig.update(challenge);
            byte[] signed = sig.sign();
            sig.initVerify(cert.getPublicKey());
            sig.update(challenge);
            if (!sig.verify(signed)) throw new GeneralSecurityException();
            System.out.println("PASS: private key can sign and certificate verifies signature");
            System.out.println("YT_SIGNING_CHECK_PASSED");
        } catch (Exception e) {
            // No exception message, stack trace, key bytes, password or secret value in public logs.
            System.out.println("FAIL: " + stage);
            System.exit(1);
        } finally {
            if (store != null) Arrays.fill(store, '\0');
            if (password != null) Arrays.fill(password, '\0');
            if (bytes != null) Arrays.fill(bytes, (byte) 0);
        }
    }
}
