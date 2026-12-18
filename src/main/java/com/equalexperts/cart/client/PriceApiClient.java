package com.equalexperts.cart.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.regex.Pattern;

/** Gets a product's title and price from the price API: GET {base-url}/{product}.json. */
@Component
public class PriceApiClient {

    private static final Pattern VALID_NAME = Pattern.compile("[a-z]+");

    private final RestClient restClient;

    public PriceApiClient(RestClient.Builder builder, @Value("${price-api.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public Product getProduct(String productName) {
        // Product names are plain lowercase words; anything else can't be a product and shouldn't reach the URL.
        if (productName == null || !VALID_NAME.matcher(productName).matches()) {
            throw new ProductNotFoundException(productName);
        }
        Product product = restClient.get()
                .uri("/{product}.json", productName)
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, response) -> {
                    throw new ProductNotFoundException(productName);
                })
                .body(Product.class);
        if (product == null || product.price() == null) {
            throw new RestClientException("Price API returned no price for " + productName);
        }
        return product;
    }
}
