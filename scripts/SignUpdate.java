import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;

// Run with JDK 17. The release key stays in memory. Sign the exact compact UTF-8 bytes.
class SignUpdate {
    static final String PIN = "2cdd96a90346df080252275e182b34ba162eedf7409a0151197153f07d0afff7";

    public static void main(String[] args) throws Exception {
        var path = Path.of(args[0]);
        var payload = Files.readString(path);
        if (!payload.startsWith("{\"version\":") || !payload.endsWith("}")) {
            throw new IllegalArgumentException("Expected the compact release manifest");
        }
        var store = KeyStore.getInstance("JKS");
        var data = Base64.getMimeDecoder().decode(System.getenv("KEYSTORE_FILE"));
        store.load(new ByteArrayInputStream(data), System.getenv("KEYSTORE_PASSWORD").toCharArray());
        var alias = System.getenv("KEY_ALIAS");
        var key = store.getCertificate(alias).getPublicKey();
        var digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
        if (!HexFormat.of().formatHex(digest).equals(PIN)) throw new SecurityException("Unexpected release key");
        var signature = Signature.getInstance("SHA256withRSA");
        signature.initSign((PrivateKey) store.getKey(alias, System.getenv("KEY_PASSWORD").toCharArray()));
        signature.update(Files.readAllBytes(path));
        var result = signature.sign();
        signature.initVerify(key);
        signature.update(Files.readAllBytes(path));
        if (!signature.verify(result)) throw new SecurityException("Signature verification failed");
        var signed = "{\"signature\":\"" + Base64.getEncoder().encodeToString(result) + "\"," + payload.substring(1);
        if (signed.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 5000) {
            throw new IllegalArgumentException("Signed update exceeds 5000 bytes");
        }
        Files.writeString(path, signed);
    }
}
