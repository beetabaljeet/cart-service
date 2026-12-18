package com.equalexperts.cart.controller;

import com.equalexperts.cart.client.ProductNotFoundException;
import com.equalexperts.cart.model.Cart;
import com.equalexperts.cart.model.CartItem;
import com.equalexperts.cart.service.CartService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CartController.class)
class CartControllerTest {

    private static final Cart CART = Cart.of(List.of(
            new CartItem("cornflakes", "Corn Flakes", new BigDecimal("2.52"), 2),
            new CartItem("weetabix", "Weetabix", new BigDecimal("9.98"), 1)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CartService cartService;

    private ResultActions add(String body) throws Exception {
        return mvc.perform(post("/cart/items").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void addItemReturns201WithTheCart() throws Exception {
        when(cartService.addItem("weetabix", 1)).thenReturn(CART);

        add("{\"product\": \"weetabix\", \"quantity\": 1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].product").value("cornflakes"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.total").value(16.90));
    }

    @Test
    void getCartReturnsItemsAndTotals() throws Exception {
        when(cartService.getCart()).thenReturn(CART);

        mvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[1].title").value("Weetabix"))
                .andExpect(jsonPath("$.subtotal").value(15.02))
                .andExpect(jsonPath("$.tax").value(1.88))
                .andExpect(jsonPath("$.total").value(16.90));
    }

    @Test
    void deleteClearsTheCart() throws Exception {
        mvc.perform(delete("/cart")).andExpect(status().isNoContent());

        verify(cartService).clear();
    }

    @Test
    void unknownProductReturns404() throws Exception {
        when(cartService.addItem("granola", 1)).thenThrow(new ProductNotFoundException("granola"));

        add("{\"product\": \"granola\", \"quantity\": 1}").andExpect(status().isNotFound());
    }

    @Test
    void invalidRequestsReturn400WithoutReachingTheService() throws Exception {
        add("{\"product\": \"cornflakes\", \"quantity\": 0}").andExpect(status().isBadRequest());
        add("{\"quantity\": 1}").andExpect(status().isBadRequest());
        add("not json").andExpect(status().isBadRequest());

        verify(cartService, never()).addItem(anyString(), anyInt());
    }

    @Test
    void priceApiFailureReturns502() throws Exception {
        when(cartService.addItem("cornflakes", 1)).thenThrow(new ResourceAccessException("timed out"));

        add("{\"product\": \"cornflakes\", \"quantity\": 1}").andExpect(status().isBadGateway());
    }
}
