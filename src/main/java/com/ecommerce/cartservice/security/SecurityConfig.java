package com.ecommerce.cartservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Cart routes are public, as at the gateway, so guests can fill a cart before they log in. When a request has an
 * access token, Spring checks it with the auth service's public keys (jwk-set-uri, key picked by kid) and the cart
 * is the customer's (token subject). Without one, the guestId cookie picks the cart. A token that is present but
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

    /**
     * Local development only: accept HS256 tokens signed with a shared secret, so you can run the service and the
     * Postman collection without an auth service. Never enable the "local" profile in EKS.
     */
    @Bean
    @Profile("local")
    JwtDecoder localJwtDecoder(@Value("${app.security.local-hmac-secret}") String secret) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
