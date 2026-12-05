package com.chatterstream.media;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Minimal, dependency-free MP4 inspection.
 *
 * <p>Only two questions are answered: does the file begin with an ISO base
 * media {@code ftyp} box, and what duration does the movie header
 * ({@code moov/mvhd}) declare? The box walker honours 32-bit sizes, 64-bit
 * extended sizes, "box extends to end of file" sizes, and a {@code moov} box
 * that appears after the media data at the end of the file.</p>
 */
public final class Mp4Validator {

    /** Number of leading bytes inspected for the signature. */
    public static final int SIGNATURE_LENGTH = 12;
    private static final long MAX_MOOV_BYTES = 32L * 1024L * 1024L;

    private Mp4Validator() {
        // utility class
    }

    /**
     * Checks the ISO base media signature at the start of a byte array.
     *
     * @param header at least twelve bytes
     * @return true when bytes 4-7 are {@code ftyp}
     */
    public static boolean hasFtyp(byte[] header) {
        if (header == null || header.length < SIGNATURE_LENGTH) {
            return false;
        }
        return header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p';
    }

    /**
     * Checks the signature of a file.
     *
     * @param file candidate video
     * @return true when the first box is {@code ftyp}
     * @throws IOException when the file cannot be read
     */
    public static boolean hasFtyp(Path file) throws IOException {
        byte[] header = new byte[SIGNATURE_LENGTH];
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            if (raf.length() < SIGNATURE_LENGTH) {
                return false;
            }
            raf.readFully(header);
        }
        return hasFtyp(header);
    }

    /**
     * Reads the movie duration from {@code moov/mvhd}.
     *
     * @param file MP4 file
     * @return duration in milliseconds, or {@code -1} when it cannot be found
     * @throws IOException on read failure
     */
    public static long durationMillis(Path file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            long length = raf.length();
            long position = 0L;
            while (position + 8L <= length) {
                raf.seek(position);
                long size = readUInt32(raf);
                String type = readType(raf);
                long headerSize = 8L;
                if (size == 1L) {
                    size = readUInt64(raf);
                    headerSize = 16L;
                } else if (size == 0L) {
                    size = length - position;
                }
                if (size < headerSize || position + size > length) {
                    break;
                }
                if ("moov".equals(type)) {
                    long payload = size - headerSize;
                    if (payload <= 0L || payload > MAX_MOOV_BYTES) {
                        return -1L;
                    }
                    byte[] data = new byte[(int) payload];
                    raf.seek(position + headerSize);
                    raf.readFully(data);
                    long duration = findMvhd(data);
                    if (duration >= 0L) {
                        return duration;
                    }
                }
                position += size;
            }
        }
        return -1L;
    }

    private static long findMvhd(byte[] data) {
        int index = indexOf(data, "mvhd");
        while (index >= 0) {
            int payload = index + 4;
            if (payload < data.length) {
                int version = data[payload] & 0xff;
                long timescale;
                long duration;
                if (version == 1) {
                    if (payload + 32 > data.length) {
                        return -1L;
                    }
                    timescale = readUInt32(data, payload + 20);
                    duration = readUInt64(data, payload + 24);
                } else {
                    if (payload + 20 > data.length) {
                        return -1L;
                    }
                    timescale = readUInt32(data, payload + 12);
                    duration = readUInt32(data, payload + 16);
                }
                if (timescale > 0L && duration > 0L && duration != 0xFFFFFFFFL) {
                    return Math.max(1L, duration * 1000L / timescale);
                }
            }
            index = indexOf(data, "mvhd", index + 4);
        }
        return -1L;
    }

    private static long readUInt32(RandomAccessFile raf) throws IOException {
        return Integer.toUnsignedLong(raf.readInt());
    }

    private static long readUInt64(RandomAccessFile raf) throws IOException {
        long value = raf.readLong();
        if (value < 0L) {
            throw new EOFException("MP4 box size out of range");
        }
        return value;
    }

    private static String readType(RandomAccessFile raf) throws IOException {
        byte[] type = new byte[4];
        raf.readFully(type);
        return new String(type, StandardCharsets.ISO_8859_1);
    }

    private static long readUInt32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xff) << 24)
                | ((long) (data[offset + 1] & 0xff) << 16)
                | ((long) (data[offset + 2] & 0xff) << 8)
                | (data[offset + 3] & 0xffL);
    }

    private static long readUInt64(byte[] data, int offset) {
        long high = readUInt32(data, offset);
        long low = readUInt32(data, offset + 4);
        return (high << 32) | low;
    }

    private static int indexOf(byte[] data, String needle) {
        return indexOf(data, needle, 0);
    }

    private static int indexOf(byte[] data, String needle, int from) {
        byte[] pattern = needle.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = Math.max(0, from); i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    /**
     * Returns the exact byte length of a readable file, or zero.
     *
     * @param file file
     * @return size in bytes
     */
    public static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0L;
        }
    }
}
