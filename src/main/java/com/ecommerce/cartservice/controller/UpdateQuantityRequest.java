package com.ecommerce.cartservice.controller;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The new quantity of a line; 0 removes it. */
public record UpdateQuantityRequest(@NotNull @Min(0) Integer quantity) {
}
