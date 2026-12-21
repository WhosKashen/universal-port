import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.util.Base64;

/**
 * Repository maintainer tool. Needs only a JDK 17+ (no dependencies):
 *   java tools/RepoTool.java keygen <outDir>          -> private.pk8.b64, public.x509.b64
 *   java tools/RepoTool.java sign <private.pk8.b64> <file>   -> prints base64 ECDSA signature
 *   java tools/RepoTool.java sha256 <file>            -> prints sha256 hex
 * Keep private.pk8.b64 off GitHub. Only the public key is embedded in the app.
 */
public class RepoTool {
    public static void main(String[] a) throws Exception {
        if (a.length < 2) { System.err.println("usage: keygen <dir> | sign <key> <file> | sha256 <file>"); System.exit(2); }
        switch (a[0]) {
            case "keygen" -> {
                KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
                g.initialize(new ECGenParameterSpec("secp256r1"));
                KeyPair kp = g.generateKeyPair();
                Path d = Paths.get(a[1]); Files.createDirectories(d);
                Files.writeString(d.resolve("private.pk8.b64"), Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()));
                Files.writeString(d.resolve("public.x509.b64"), Base64.getEncoder().encodeToString(kp.getPublic().getEncoded()));
                System.out.println("Wrote keys to " + d);
            }
            case "sign" -> {
                byte[] k = Base64.getDecoder().decode(Files.readString(Paths.get(a[1])).trim());
                PrivateKey pk = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(k));
                Signature s = Signature.getInstance("SHA256withECDSA");
                s.initSign(pk); s.update(Files.readAllBytes(Paths.get(a[2])));
                System.out.println(Base64.getEncoder().encodeToString(s.sign()));
            }
            case "sha256" -> {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                StringBuilder sb = new StringBuilder();
                for (byte b : md.digest(Files.readAllBytes(Paths.get(a[1])))) sb.append(String.format("%02x", b));
                System.out.println(sb);
            }
            default -> { System.err.println("unknown command"); System.exit(2); }
        }
    }
}
