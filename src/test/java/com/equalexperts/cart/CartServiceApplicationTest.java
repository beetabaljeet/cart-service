package com.equalexperts.cart;

import com.equalexperts.cart.client.PriceApiClient;
import com.equalexperts.cart.client.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the README example through controller, service and repository, with only the price API stubbed. */
@SpringBootTest
@AutoConfigureMockMvc
class CartServiceApplicationTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PriceApiClient priceApiClient;

    private void add(String product) throws Exception {
        mvc.perform(post("/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\": \"%s\", \"quantity\": 1}".formatted(product)))
                .andExpect(status().isCreated());
    }

    @Test
    void readmeExampleEndToEnd() throws Exception {
        when(priceApiClient.getProduct("cornflakes")).thenReturn(new Product("Corn Flakes", new BigDecimal("2.52")));
        when(priceApiClient.getProduct("weetabix")).thenReturn(new Product("Weetabix", new BigDecimal("9.98")));

        add("cornflakes");
        add("cornflakes");
        add("weetabix");

        mvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[1].quantity").value(1))
                .andExpect(jsonPath("$.subtotal").value(15.02))
                .andExpect(jsonPath("$.tax").value(1.88))
                .andExpect(jsonPath("$.total").value(16.90));
    }
}
