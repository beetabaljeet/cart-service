package com.ecommerce.cartservice.controller;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** product is the catalog item id. */
public record AddItemRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = CartController.PRODUCT_ID, message = "not a catalog item id") String product,
        @Min(1) int quantity) {
}
