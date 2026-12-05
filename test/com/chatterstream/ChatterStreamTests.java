package com.chatterstream;

/**
 * Entry point for the dependency-free test suite.
 *
 * <p>Usage: {@code java -cp "out;test-out" com.chatterstream.ChatterStreamTests}
 * (use {@code :} instead of {@code ;} on Unix). Exits with status 1 when any
 * test fails, so CI and the run scripts can stop immediately.</p>
 */
public final class ChatterStreamTests {

    private ChatterStreamTests() {
        // entry point
    }

    /**
     * Runs every suite and exits with a non-zero status on failure.
     *
     * @param args ignored
     */
    public static void main(String[] args) {
        System.out.println("=====================================================");
        System.out.println(" Chatter Stream test suite");
        System.out.println(" Java " + System.getProperty("java.version")
                + " | " + System.getProperty("os.name"));
        System.out.println("=====================================================");
        TestRunner runner = new TestRunner();
        SecurityTests.run(runner);
        ServiceTests.run(runner);
        PersistenceTests.run(runner);
        WebTests.run(runner);
        MediaTests.run(runner);
        int failures = runner.summary();
        System.exit(failures == 0 ? 0 : 1);
    }
}
