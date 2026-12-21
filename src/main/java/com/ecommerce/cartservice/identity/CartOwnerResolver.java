package com.ecommerce.cartservice.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Picks the cart for a request. A valid access token wins: its subject is the customer id (the same id customer
 * service and order service use). Without a token, the guestId cookie picks the guest cart.
 */
@Component
public class CartOwnerResolver {

    private final GuestCookies guestCookies;

    public CartOwnerResolver(GuestCookies guestCookies) {
        this.guestCookies = guestCookies;
    }

    /** For reads: the owner, or empty for a guest who has no cart yet. No cookie is set. */
    public Optional<CartOwner> find(Authentication authentication, HttpServletRequest request) {
        return userId(authentication).map(CartOwner::user)
                .or(() -> guestCookies.read(request).map(CartOwner::guest));
    }

    /** For changes: a guest without a cookie gets a new guest id and a Set-Cookie header. */
    public CartOwner resolveForChange(Authentication authentication, HttpServletRequest request,
                                      HttpServletResponse response) {
        Optional<String> userId = userId(authentication);
        if (userId.isPresent()) {
            return CartOwner.user(userId.get());
        }
        String guestId = guestCookies.read(request).orElseGet(() -> UUID.randomUUID().toString());
        // Sent on every change, so the cookie's expiry moves with the cart's.
        guestCookies.write(response, guestId);
        return CartOwner.guest(guestId);
    }

    public static Optional<String> userId(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated()) {
            String subject = jwt.getToken().getSubject();
            if (subject != null && !subject.isBlank()) {
                return Optional.of(subject);
            }
        }
        return Optional.empty();
    }
}
