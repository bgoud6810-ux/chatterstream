package com.chatterstream.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Crash-safe text file access.
 *
 * <p>Writes go to a temporary sibling file which is flushed and then moved over
 * the target using {@link StandardCopyOption#ATOMIC_MOVE} where the platform
 * supports it. A reader therefore sees either the old complete file or the new
 * complete file, never a half-written record.</p>
 */
public final class FileStore {

    private FileStore() {
        // utility class
    }

    /**
     * Reads a UTF-8 file, returning an empty list when it does not exist.
     *
     * @param file target file
     * @return all lines
     * @throws IOException on read failure
     */
    public static List<String> readLines(Path file) throws IOException {
        if (!Files.exists(file)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    /**
     * Atomically replaces a file with the supplied lines.
     *
     * @param file target file
     * @param lines lines to write
     * @throws IOException on write failure
     */
    public static void writeLines(Path file, List<String> lines) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = parent.resolve(file.getFileName() + ".tmp-" + UUID.randomUUID());
        try {
            Files.write(temp, lines, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicFailure) {
                // Some file systems (notably cloud-synced folders on Windows)
                // refuse ATOMIC_MOVE when the target already exists. A same-
                // directory move without the flag still performs a rename that
                // replaces the target, so use it as a safe fallback.
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException fallbackFailure) {
                    fallbackFailure.addSuppressed(atomicFailure);
                    throw fallbackFailure;
                }
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
