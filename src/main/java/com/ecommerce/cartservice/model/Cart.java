package com.ecommerce.cartservice.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * The cart as GET /cart returns it.
 * <ul>
 *   <li>subtotal = sum of unit price x quantity</li>
 *   <li>tax = 12.5% of the subtotal</li>
 *   <li>total = subtotal + tax</li>
 * </ul>
 * Amounts are rounded up to 2 decimal places (only tax can have more than 2 in practice), and the total is the sum
 * of the rounded subtotal and the rounded tax, as in the original cart.
 */
public record Cart(List<CartItem> items, List<UnavailableItem> unavailableItems, BigDecimal subtotal,
                   BigDecimal tax, BigDecimal total) {

    public static final BigDecimal TAX_RATE = new BigDecimal("0.125");

    public static Cart of(List<CartItem> items, List<UnavailableItem> unavailableItems) {
        BigDecimal subtotal = roundUp(items.stream()
                .map(CartItem::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal tax = roundUp(subtotal.multiply(TAX_RATE));
        return new Cart(List.copyOf(items), List.copyOf(unavailableItems), subtotal, tax, subtotal.add(tax));
    }

    public static Cart empty() {
        return of(List.of(), List.of());
    }

    private static BigDecimal roundUp(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.CEILING);
    }
}
