package com.chatterstream.web;

import com.chatterstream.exception.AuthException;
import com.chatterstream.exception.ValidationException;
import com.chatterstream.model.User;
import java.io.IOException;

/**
 * Registration, login and logout.
 */
public final class AuthHandler {

    private final SessionManager sessions;
    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param sessions session manager
     * @param renderer HTML renderer
     */
    public AuthHandler(SessionManager sessions, HtmlRenderer renderer) {
        this.sessions = sessions;
        this.renderer = renderer;
    }

    /**
     * Shows a login or registration form.
     *
     * @param ctx request context
     * @param mode {@code login} or {@code register}
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx, String mode) throws IOException {
        if (ctx.isLoggedIn()) {
            ctx.redirect("/");
            return;
        }
        ctx.html(200, renderer.auth(ctx, mode, null, ""));
    }

    /**
     * Processes a login form.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void login(RequestContext ctx) throws IOException {
        String username = ctx.form("username");
        try {
            User user = ctx.services().auth.login(username, ctx.form("password"));
            SessionManager.Session fresh = sessions.login(ctx.exchange(), ctx.session(), user.id());
            fresh.flash("success", "Welcome back, @" + user.username() + "!");
            ctx.redirect("/");
        } catch (AuthException | ValidationException e) {
            ctx.html(401, renderer.auth(ctx, "login", e.getMessage(), username));
        }
    }

    /**
     * Processes a registration form, then logs the new user in.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void register(RequestContext ctx) throws IOException {
        String username = ctx.form("username");
        try {
            User user = ctx.services().auth.register(username, ctx.form("password"),
                    ctx.form("confirm"));
            SessionManager.Session fresh = sessions.login(ctx.exchange(), ctx.session(), user.id());
            fresh.flash("success", "Welcome to Chatter Stream, @" + user.username() + "!");
            ctx.redirect("/");
        } catch (ValidationException e) {
            ctx.html(400, renderer.auth(ctx, "register", e.getMessage(), username));
        }
    }

    /**
     * Processes logout, always via POST with a CSRF token.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void logout(RequestContext ctx) throws IOException {
        sessions.logout(ctx.exchange(), ctx.session());
        ctx.redirect("/login");
    }
}
