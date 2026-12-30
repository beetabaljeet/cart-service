package com.ecommerce.cartservice.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cart routes are public, as at the gateway, so guests can fill a cart before they log in. When a request has an
 * access token, Spring checks it as a Keycloak token from realm {@code shop}: RS256 signature with the realm's public
 * keys (found through {@code spring.security.oauth2.resourceserver.jwt.issuer-uri}, key picked by kid), expiry, and
 * that {@code iss} is that realm. The cart is then the customer's (token subject, the same id customer and order
 * services use). Without one, the guestId cookie picks the cart. A token that is present but
 * invalid or expired gets 401, so the app refreshes it instead of silently showing the guest cart.
 * POST /cart/merge needs a token, because it moves the guest cart into the customer's.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.POST, "/cart/merge").authenticated()
                        .requestMatchers("/cart", "/cart/**").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
