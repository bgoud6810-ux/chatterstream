package com.chatterstream.web;

import com.chatterstream.media.ByteRange;
import com.chatterstream.media.ImageValidator;
import com.chatterstream.media.MediaStore;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Serves uploaded videos, images and the whitelisted login background.
 *
 * <p>Video responses implement the HTTP byte-range contract expected by HTML5
 * players: {@code Accept-Ranges: bytes}, {@code 206 Partial Content},
 * {@code Content-Range} and an exact {@code Content-Length}. Invalid ranges get
 * {@code 416} with a {@code bytes *}{@code /length} header.</p>
 */
public final class MediaHandler {

    private final HtmlRenderer renderer;
    private final MediaStore media;
    private final StaticAssets staticAssets;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer for friendly 404 pages
     * @param media media store
     * @param staticAssets static whitelist
     */
    public MediaHandler(HtmlRenderer renderer, MediaStore media, StaticAssets staticAssets) {
        this.renderer = renderer;
        this.media = media;
        this.staticAssets = staticAssets;
    }

    /**
     * Serves a stored video with full range support.
     *
     * @param ctx request context
     * @param id video id
     * @throws IOException on write failure
     */
    public void serveVideo(RequestContext ctx, String id) throws IOException {
        Path file = media.videoFile(id);
        if (file == null) {
            ctx.html(404, renderer.error(ctx, 404, "That video could not be found."));
            return;
        }
        serveFile(ctx, file, "video/mp4", "public, max-age=86400");
    }

    /**
     * Serves a stored image with a sniffed MIME type.
     *
     * @param ctx request context
     * @param id image id
     * @throws IOException on write failure
     */
    public void serveImage(RequestContext ctx, String id) throws IOException {
        Path file = media.imageFile(id);
        if (file == null) {
            ctx.html(404, renderer.error(ctx, 404, "That photo could not be found."));
            return;
        }
        serveFile(ctx, file, ImageValidator.contentType(file), "public, max-age=86400");
    }

    /**
     * Serves the whitelisted login background.
     *
     * @param ctx request context
     * @param path normalised static path
     * @throws IOException on write failure
     */
    public void serveStatic(RequestContext ctx, String path) throws IOException {
        Path file = staticAssets.resolve(path);
        if (file == null || !Files.isRegularFile(file)) {
            ctx.empty(404);
            return;
        }
        serveFile(ctx, file, "image/png", "public, max-age=86400");
    }

    private void serveFile(RequestContext ctx, Path file, String contentType, String cacheControl)
            throws IOException {
        long length = Files.size(file);
        var headers = ctx.exchange().getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Accept-Ranges", "bytes");
        headers.set("Cache-Control", cacheControl);
        headers.set("X-Content-Type-Options", "nosniff");

        String rangeHeader = ctx.exchange().getRequestHeaders().getFirst("Range");
        long start = 0L;
        long end = length - 1L;
        int status = 200;
        if (rangeHeader != null) {
            Optional<ByteRange> parsed = ByteRange.parse(rangeHeader, length);
            if (parsed.isEmpty()) {
                headers.set("Content-Range", "bytes */" + length);
                ctx.exchange().sendResponseHeaders(416, -1);
                ctx.exchange().close();
                return;
            }
            ByteRange range = parsed.get();
            start = range.start();
            end = range.end();
            status = 206;
            headers.set("Content-Range", "bytes " + start + "-" + end + "/" + length);
        }
        long contentLength = Math.max(0L, end - start + 1L);
        ctx.exchange().sendResponseHeaders(status, contentLength);
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r");
             OutputStream output = ctx.exchange().getResponseBody()) {
            raf.seek(start);
            byte[] buffer = new byte[64 * 1024];
            long remaining = contentLength;
            while (remaining > 0L) {
                int read = raf.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read < 0) {
                    break;
                }
                output.write(buffer, 0, read);
                remaining -= read;
            }
        }
    }
}
