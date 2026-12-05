package com.chatterstream;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Minimal test runner with assertions and a pass/fail summary.
 *
 * <p>No JUnit, no external libraries. Tests throw {@link AssertionError} on
 * failure; the runner records the failure and keeps going so one run reports
 * every problem. {@link #summary()} returns the number of failures, which the
 * main test class uses as the process exit code.</p>
 */
public final class TestRunner {

    /**
     * A test body that may throw.
     */
    @FunctionalInterface
    public interface Body {
        void run() throws Exception;
    }

    private int run;
    private int passed;
    private final List<String> failures = new ArrayList<>();

    /**
     * Runs one named test.
     *
     * @param name human-readable test name
     * @param body test code
     */
    public void test(String name, Body body) {
        run++;
        int index = run;
        try {
            body.run();
            passed++;
            System.out.printf("PASS %02d  %s%n", index, name);
        } catch (Throwable error) {
            String detail = error.getClass().getSimpleName() + ": " + error.getMessage();
            failures.add(name + " -> " + detail);
            System.out.printf("FAIL %02d  %s%n      %s%n", index, name, detail);
        }
    }

    /**
     * Asserts that a condition is true.
     *
     * @param message failure message
     * @param condition condition
     */
    public void assertTrue(String message, boolean condition) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /**
     * Asserts that a condition is false.
     *
     * @param message failure message
     * @param condition condition
     */
    public void assertFalse(String message, boolean condition) {
        assertTrue(message, !condition);
    }

    /**
     * Asserts equality using {@link Objects#equals(Object, Object)}.
     *
     * @param expected expected value
     * @param actual actual value
     */
    public void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /**
     * Asserts inequality.
     *
     * @param unexpected value that must not match
     * @param actual actual value
     */
    public void assertNotEquals(Object unexpected, Object actual) {
        if (Objects.equals(unexpected, actual)) {
            throw new AssertionError("did not expect <" + actual + ">");
        }
    }

    /**
     * Asserts that a string contains a substring.
     *
     * @param haystack text to search
     * @param needle required substring
     */
    public void assertContains(String haystack, String needle) {
        if (haystack == null || !haystack.contains(needle)) {
            throw new AssertionError("expected text to contain <" + needle + ">");
        }
    }

    /**
     * Asserts that a string does not contain a substring.
     *
     * @param haystack text to search
     * @param needle forbidden substring
     */
    public void assertNotContains(String haystack, String needle) {
        if (haystack != null && haystack.contains(needle)) {
            throw new AssertionError("expected text not to contain <" + needle + ">");
        }
    }

    /**
     * Asserts that a body throws an expected exception type.
     *
     * @param expected expected exception class
     * @param body code that should throw
     * @param <T> exception type
     * @return the caught exception
     */
    public <T extends Throwable> T assertThrows(Class<T> expected, Body body) {
        try {
            body.run();
        } catch (Throwable error) {
            if (expected.isInstance(error)) {
                return expected.cast(error);
            }
            throw new AssertionError("expected " + expected.getSimpleName() + " but got "
                    + error.getClass().getSimpleName() + ": " + error.getMessage());
        }
        throw new AssertionError("expected " + expected.getSimpleName() + " but nothing was thrown");
    }

    /**
     * Fails immediately.
     *
     * @param message failure message
     */
    public void fail(String message) {
        throw new AssertionError(message);
    }

    /**
     * Prints the final summary.
     *
     * @return number of failed tests
     */
    public int summary() {
        System.out.println();
        System.out.println("-----------------------------------------------------");
        System.out.println("TEST SUMMARY");
        System.out.println("  Tests run:    " + run);
        System.out.println("  Passed:       " + passed);
        System.out.println("  Failed:       " + failures.size());
        if (!failures.isEmpty()) {
            System.out.println("  Failures:");
            for (String failure : failures) {
                System.out.println("    - " + failure);
            }
        }
        System.out.println("  Result:       " + (failures.isEmpty() ? "PASS" : "FAIL"));
        System.out.println("-----------------------------------------------------");
        return failures.size();
    }
}
