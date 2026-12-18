package com.equalexperts.cart.controller;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AddItemRequest(@NotBlank String product, @Min(1) int quantity) {
}
