package com.chatterstream;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.util.HashtagParser;
import com.chatterstream.util.HtmlEscaper;
import com.chatterstream.util.PasswordHasher;
import com.chatterstream.util.TimeFormatter;
import com.chatterstream.util.Validator;
import java.util.Set;

/**
 * Tests for pure utilities: hashing, validation, escaping, parsing and time.
 */
public final class SecurityTests {

    private SecurityTests() {
        // suite
    }

    /**
     * Runs the utility and security tests.
     *
     * @param t runner
     */
    public static void run(TestRunner t) {
        t.test("Password hashing uses a random salt and verifies", () -> {
            PasswordHasher hasher = new PasswordHasher();
            PasswordHasher.HashedPassword first = hasher.hash("secret123");
            PasswordHasher.HashedPassword second = hasher.hash("secret123");
            t.assertNotEquals(first.hash(), second.hash());
            t.assertNotEquals(first.salt(), second.salt());
            t.assertTrue("correct password verifies",
                    hasher.verify("secret123", first.hash(), first.salt()));
        });

        t.test("Password verification rejects a wrong password", () -> {
            PasswordHasher hasher = new PasswordHasher();
            PasswordHasher.HashedPassword hashed = hasher.hash("correct-horse");
            t.assertFalse("wrong password fails",
                    hasher.verify("wrong-horse", hashed.hash(), hashed.salt()));
            t.assertFalse("malformed salt fails safely",
                    hasher.verify("correct-horse", hashed.hash(), "not base64!!"));
        });

        t.test("Username validation enforces length and alphabet", () -> {
            t.assertEquals("Alice_1", Validator.requireUsername(" Alice_1 "));
            t.assertThrows(ValidationException.class, () -> Validator.requireUsername("ab"));
            t.assertThrows(ValidationException.class, () -> Validator.requireUsername("bad name"));
            t.assertThrows(ValidationException.class,
                    () -> Validator.requireUsername("a".repeat(21)));
            t.assertThrows(ValidationException.class, () -> Validator.requireUsername(""));
        });

        t.test("Password validation enforces the six character minimum", () -> {
            t.assertThrows(ValidationException.class, () -> Validator.requirePassword("12345"));
            Validator.requirePassword("123456");
            t.assertThrows(ValidationException.class,
                    () -> Validator.requirePassword("x".repeat(129)));
        });

        t.test("Post length accepts 280 and rejects 281 characters", () -> {
            String max = "a".repeat(280);
            t.assertEquals(max, Validator.requirePostContent(max));
            t.assertThrows(ValidationException.class,
                    () -> Validator.requirePostContent("a".repeat(281)));
            t.assertThrows(ValidationException.class,
                    () -> Validator.requirePostContent("   "));
        });

        t.test("Redirect validation rejects external and protocol-relative targets", () -> {
            t.assertEquals("/post/abc", Validator.safeRedirect("/post/abc", "/"));
            t.assertEquals("/", Validator.safeRedirect("https://evil.example", "/"));
            t.assertEquals("/", Validator.safeRedirect("//evil.example", "/"));
            t.assertEquals("/", Validator.safeRedirect("/\\evil", "/"));
            t.assertEquals("/", Validator.safeRedirect("javascript:alert(1)", "/"));
            t.assertEquals("/", Validator.safeRedirect("/ok\r\nSet-Cookie: x", "/"));
        });

        t.test("HTML escaping neutralises tags, quotes and ampersands", () -> {
            String escaped = HtmlEscaper.escape("<script>alert(\"x\") & 'y'</script>");
            t.assertContains(escaped, "&lt;script&gt;");
            t.assertContains(escaped, "&quot;x&quot;");
            t.assertContains(escaped, "&#39;y&#39;");
            t.assertContains(escaped, "&amp;");
            t.assertNotContains(escaped, "<script>");
        });

        t.test("Linkification happens after escaping and is XSS-safe", () -> {
            String html = HtmlEscaper.escapeAndLinkify(
                    "<script>alert(\"x\")</script> #java @alice email a@b.com");
            t.assertNotContains(html, "<script>");
            t.assertContains(html, "&lt;script&gt;");
            t.assertContains(html, "href=\"/tag/java\"");
            t.assertContains(html, "href=\"/u/alice\"");
            t.assertContains(html, "email a@b.com");
        });

        t.test("Escaped entities are not mistaken for hashtags", () -> {
            String html = HtmlEscaper.escapeAndLinkify(
                    "this morning's market & more #coffee");
            t.assertContains(html, "morning&#39;s market");
            t.assertNotContains(html, "href=\"/tag/39\"");
            t.assertNotContains(html, "href=\"/tag/amp\"");
            t.assertContains(html, "&amp; more");
            t.assertContains(html, "href=\"/tag/coffee\"");
        });

        t.test("Hashtags and mentions parse without duplicates or e-mail false positives", () -> {
            Set<String> tags = HashtagParser.extractHashtags(
                    "Hello #Java #java #security_1 mail a@b.com");
            t.assertEquals(Set.of("java", "security_1"), tags);
            Set<String> mentions = HashtagParser.extractMentions(
                    "@Alice_2 and @bob plus a@b.com and @ab");
            t.assertEquals(Set.of("alice_2", "bob"), mentions);
        });

        t.test("Relative time formatting covers minutes, hours and days", () -> {
            long now = 1_700_000_000_000L;
            t.assertEquals("just now", TimeFormatter.relative(now - 10_000L, now));
            t.assertEquals("1m", TimeFormatter.relative(now - 90_000L, now));
            t.assertEquals("3h", TimeFormatter.relative(now - 3L * 3_600_000L, now));
            t.assertEquals("2d", TimeFormatter.relative(now - 2L * 86_400_000L, now));
        });
    }
}
