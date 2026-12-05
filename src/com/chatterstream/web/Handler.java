package com.chatterstream.web;

import java.io.IOException;

/**
 * Contract implemented by feature handlers.
 *
 * <p>Handlers are thin: they parse route parameters, call services and render
 * a response. They never access repositories directly.</p>
 */
@FunctionalInterface
public interface Handler {

    /**
     * Handles a request.
     *
     * @param ctx request context with parsed query, form and session
     * @throws IOException when the response cannot be written
     */
    void handle(RequestContext ctx) throws IOException;
}
