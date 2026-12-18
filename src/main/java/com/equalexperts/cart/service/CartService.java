package com.equalexperts.cart.service;

import com.equalexperts.cart.client.PriceApiClient;
import com.equalexperts.cart.client.Product;
import com.equalexperts.cart.model.Cart;
import com.equalexperts.cart.model.CartItem;
import com.equalexperts.cart.repository.CartRepository;
import org.springframework.stereotype.Service;

/**
 * Adds products to the cart and returns its state.
 * Adding a product already in the cart increases its quantity; its price is looked up once, when it is first added.
 */
@Service
public class CartService {

    private final CartRepository cartRepository;
    private final PriceApiClient priceApiClient;

    public CartService(CartRepository cartRepository, PriceApiClient priceApiClient) {
        this.cartRepository = cartRepository;
        this.priceApiClient = priceApiClient;
    }

    /** Synchronized so that two concurrent adds of the same product can't lose a quantity. */
    public synchronized Cart addItem(String product, int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }
        CartItem item = cartRepository.findByProduct(product)
                .map(existing -> existing.withAddedQuantity(quantity))
                .orElseGet(() -> newItem(product, quantity));
        cartRepository.save(item);
        return getCart();
    }

    public Cart getCart() {
        return Cart.of(cartRepository.findAll());
    }

    public void clear() {
        cartRepository.deleteAll();
    }

    private CartItem newItem(String productName, int quantity) {
        Product product = priceApiClient.getProduct(productName);
        return new CartItem(productName, product.title(), product.price(), quantity);
    }
}
