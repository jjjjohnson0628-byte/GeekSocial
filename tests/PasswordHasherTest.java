public class PasswordHasherTest {
    public static void main(String[] args) {
        int failures = 0;
        failures += check("hash is salted pbkdf2", () -> {
            String hash = PasswordHasher.hash("secret1");
            assertTrue(hash.startsWith("pbkdf2$"), hash);
            assertTrue(!hash.contains("secret1"), "hash leaked password");
            assertTrue(PasswordHasher.verify("secret1", hash), "verify failed");
            assertTrue(!PasswordHasher.verify("wrong", hash), "wrong password accepted");
        });
        failures += check("same password hashes differently", () -> {
            String a = PasswordHasher.hash("secret1");
            String b = PasswordHasher.hash("secret1");
            assertTrue(!a.equals(b), "hashes should use unique salts");
        });
        failures += check("legacy sha256 still verifies", () -> {
            String legacy = PasswordHasher.sha256Hex("test");
            assertTrue(PasswordHasher.isLegacySha256(legacy), "legacy detect");
            assertTrue(PasswordHasher.verify("test", legacy), "legacy verify");
            assertTrue(PasswordHasher.needsRehash(legacy), "legacy needs rehash");
        });
        if (failures > 0) {
            System.err.println(failures + " password tests failed");
            System.exit(1);
        }
        System.out.println("PasswordHasher tests passed");
    }

    private static int check(String name, Runnable test) {
        try {
            test.run();
            System.out.println("PASS " + name);
            return 0;
        } catch (Throwable t) {
            System.err.println("FAIL " + name + ": " + t.getMessage());
            return 1;
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
