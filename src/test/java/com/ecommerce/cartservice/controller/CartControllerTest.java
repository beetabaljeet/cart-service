package com.ecommerce.cartservice.controller;

import com.ecommerce.cartservice.config.AppProperties;
import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.identity.CartOwnerResolver;
import com.ecommerce.cartservice.identity.GuestCookies;
import com.ecommerce.cartservice.exception.NotEnoughStockException;
import com.ecommerce.cartservice.exception.ProductNotFoundException;
import com.ecommerce.cartservice.model.Cart;
import com.ecommerce.cartservice.model.CartItem;
import com.ecommerce.cartservice.model.StockStatus;
import com.ecommerce.cartservice.security.SecurityConfig;
import com.ecommerce.cartservice.service.CartService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CartController.class)
@Import({SecurityConfig.class, CartOwnerResolver.class, GuestCookies.class, CartControllerTest.Properties.class})
class CartControllerTest {

    @TestConfiguration
    @EnableConfigurationProperties(AppProperties.class)
    static class Properties {
    }

    private static final String GUEST_ID = "7a1d2c3e-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private CartService cartService;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static Cart readmeCart() {
        return Cart.of(List.of(
                new CartItem("cornflakes", "Corn Flakes", new BigDecimal("2.52"), 2, 100, StockStatus.IN_STOCK),
                new CartItem("weetabix", "Weetabix", new BigDecimal("9.98"), 1, 3, StockStatus.LOW_STOCK)), List.of());
    }

    @Test
    void customerWithTokenGetsTheirOwnCartInTheShapeOrderServiceReads() throws Exception {
        when(cartService.getCart(CartOwner.user("cust-42"))).thenReturn(readmeCart());

        mvc.perform(get("/cart").with(jwt().jwt(j -> j.subject("cust-42")))
                        .cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product").value("cornflakes"))
                .andExpect(jsonPath("$.items[0].title").value("Corn Flakes"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(2.52))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[1].stockStatus").value("LOW_STOCK"))
                .andExpect(jsonPath("$.subtotal").value(15.02))
                .andExpect(jsonPath("$.tax").value(1.88))
                .andExpect(jsonPath("$.total").value(16.90));
    }

    @Test
    void guestWithCookieGetsTheGuestCart() throws Exception {
        when(cartService.getCart(CartOwner.guest(GUEST_ID))).thenReturn(readmeCart());

        mvc.perform(get("/cart").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(16.90));
    }

    @Test
    void guestWithoutCookieGetsAnEmptyCartAndNoCookie() throws Exception {
        mvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        verify(cartService, never()).getCart(any());
    }

    @Test
    void firstAddByAGuestMakesAGuestIdCookie() throws Exception {
        when(cartService.addItem(any(), eq("cornflakes"), eq(1))).thenReturn(readmeCart());

        MvcResult result = mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"cornflakes\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith("guestId=").contains("Secure").contains("SameSite=Lax").contains("Max-Age=604800");
        String guestId = setCookie.substring("guestId=".length(), setCookie.indexOf(';'));
        verify(cartService).addItem(CartOwner.guest(guestId), "cornflakes", 1);
    }

    @Test
    void aGuestIdThatIsNotAUuidIsReplaced() throws Exception {
        when(cartService.addItem(any(), anyString(), anyInt())).thenReturn(readmeCart());

        MvcResult result = mvc.perform(post("/cart/items").cookie(new Cookie("guestId", "../cart:user:cust-42"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"cornflakes\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn();

        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).doesNotContain("cust-42");
    }

    @Test
    void customerAddsToTheirOwnCartWithoutACookie() throws Exception {
        when(cartService.addItem(CartOwner.user("cust-42"), "weetabix", 2)).thenReturn(readmeCart());

        mvc.perform(post("/cart/items").with(jwt().jwt(j -> j.subject("cust-42")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"weetabix\",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void badBodiesAre400() throws Exception {
        mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"cornflakes\",\"quantity\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"../x\",\"quantity\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/cart/items/cornflakes").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownProductIs404AndShortStockIs409() throws Exception {
        when(cartService.addItem(any(), eq("nope"), anyInt())).thenThrow(new ProductNotFoundException("nope"));
        when(cartService.addItem(any(), eq("weetabix"), anyInt())).thenThrow(new NotEnoughStockException("weetabix", 3, 4));

        mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"nope\",\"quantity\":1}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"weetabix\",\"quantity\":4}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("weetabix has only 3 left, 4 asked for"));
    }

    @Test
    void setQuantityAndRemove() throws Exception {
        when(cartService.setQuantity(CartOwner.guest(GUEST_ID), "cornflakes", 5)).thenReturn(readmeCart());
        when(cartService.removeItem(CartOwner.guest(GUEST_ID), "cornflakes")).thenReturn(Cart.empty());

        mvc.perform(put("/cart/items/cornflakes").cookie(new Cookie("guestId", GUEST_ID))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":5}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/cart/items/cornflakes").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void clearEmptiesTheCallersCart() throws Exception {
        mvc.perform(delete("/cart").with(jwt().jwt(j -> j.subject("cust-42"))))
                .andExpect(status().isNoContent());
        verify(cartService).clear(CartOwner.user("cust-42"));
    }

    @Test
    void mergeNeedsAToken() throws Exception {
        mvc.perform(post("/cart/merge").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isUnauthorized());
        verify(cartService, never()).merge(any(), any());
    }

    @Test
    void mergeMovesTheGuestCartAndRemovesTheCookie() throws Exception {
        when(cartService.merge("cust-42", GUEST_ID)).thenReturn(readmeCart());

        mvc.perform(post("/cart/merge").with(jwt().jwt(j -> j.subject("cust-42"))).cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(16.90))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
    }

    @Test
    void anInvalidTokenIs401RatherThanTheGuestCart() throws Exception {
        when(jwtDecoder.decode("expired")).thenThrow(new BadJwtException("expired"));

        mvc.perform(get("/cart").header(HttpHeaders.AUTHORIZATION, "Bearer expired").cookie(new Cookie("guestId", GUEST_ID)))
                .andExpect(status().isUnauthorized());
        verify(cartService, never()).getCart(any());
    }

    @Test
    void otherPathsAreClosed() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }
}
