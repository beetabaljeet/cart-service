package com.ecommerce.cartservice.identity;

import com.ecommerce.cartservice.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Reads and writes the guestId cookie. The id is a random UUID made here, never one the client picks: anything that
 * isn't a UUID is ignored and replaced, so a guest can't aim at another cart's key. The cookie is HttpOnly, so
 * scripts on the page can't read it, and lives as long as a guest cart does.
 */
@Component
public class GuestCookies {

    private final AppProperties.GuestCookie settings;
    private final AppProperties.Cart cart;

    public GuestCookies(AppProperties properties) {
        this.settings = properties.guestCookie();
        this.cart = properties.cart();
    }

    public Optional<String> read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (settings.name().equals(cookie.getName()) && isValid(cookie.getValue())) {
                return Optional.of(cookie.getValue().toLowerCase());
            }
        }
        return Optional.empty();
    }

    /** Sends the cookie again so its expiry moves with the cart's own expiry. */
    public void write(HttpServletResponse response, String guestId) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(guestId, cart.guestTtl().toSeconds()).toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie("", 0).toString());
    }

    private ResponseCookie cookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(settings.name(), value)
                .httpOnly(true)
                .secure(settings.secure())
                .sameSite(settings.sameSite())
                .path("/")
                .maxAge(maxAgeSeconds)
                .build();
    }

    static boolean isValid(String value) {
        if (value == null || value.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
