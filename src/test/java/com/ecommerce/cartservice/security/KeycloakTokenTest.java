package com.ecommerce.cartservice.security;

import com.ecommerce.cartservice.TestJwtDecoderConfig;
import com.ecommerce.cartservice.TestTokens;
import com.ecommerce.cartservice.config.AppProperties;
import com.ecommerce.cartservice.controller.CartController;
import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.identity.CartOwnerResolver;
import com.ecommerce.cartservice.identity.GuestCookies;
import com.ecommerce.cartservice.model.Cart;
import com.ecommerce.cartservice.service.CartService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real signed tokens through the real security chain: shaped like Keycloak's, checked by an RS256 decoder that
 * trusts only the test key and the realm's issuer. Guests keep working with the guestId cookie alone.
 */
@WebMvcTest(CartController.class)
@Import({SecurityConfig.class, CartOwnerResolver.class, GuestCookies.class, TestJwtDecoderConfig.class,
        KeycloakTokenTest.Properties.class})
class KeycloakTokenTest {

    @TestConfiguration
    @EnableConfigurationProperties(AppProperties.class)
    static class Properties {
    }

    private static final String GUEST_ID = "7a1d2c3e-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CartService cartService;

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @Test
    void guestWithoutATokenStillGetsTheGuestCart() throws Exception {
        when(cartService.getCart(CartOwner.guest(GUEST_ID))).thenReturn(Cart.of(List.of(), List.of()));

        mvc.perform(get("/cart").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk());
        verify(cartService).getCart(CartOwner.guest(GUEST_ID));
    }

    @Test
    void keycloakTokenPicksTheCustomersCartBySub() throws Exception {
        when(cartService.getCart(CartOwner.user(TestTokens.CUSTOMER_SUB))).thenReturn(Cart.of(List.of(), List.of()));

        mvc.perform(get("/cart").header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.customer()))
                        .cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk());
        verify(cartService).getCart(CartOwner.user(TestTokens.CUSTOMER_SUB));
    }

    @Test
    void keycloakTokenCanMergeTheGuestCart() throws Exception {
        when(cartService.merge(TestTokens.CUSTOMER_SUB, GUEST_ID)).thenReturn(Cart.of(List.of(), List.of()));

        mvc.perform(post("/cart/merge").header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.customer()))
                        .cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk());
        verify(cartService).merge(TestTokens.CUSTOMER_SUB, GUEST_ID);
    }

    @Test
    void badTokensAre401EvenWithAGuestCookie() throws Exception {
        for (String token : List.of(TestTokens.expired(), TestTokens.forged(), TestTokens.otherIssuer(),
                TestTokens.oldHs256(), "not-a-jwt")) {
            mvc.perform(get("/cart").header(HttpHeaders.AUTHORIZATION, bearer(token))
                            .cookie(new Cookie("guestId", GUEST_ID)))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/cart/merge").header(HttpHeaders.AUTHORIZATION, bearer(token))
                            .cookie(new Cookie("guestId", GUEST_ID)))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(cartService);
    }

    @Test
    void mergeWithoutATokenIs401() throws Exception {
        mvc.perform(post("/cart/merge").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isUnauthorized());
        verify(cartService, never()).merge(any(), any());
    }
}
