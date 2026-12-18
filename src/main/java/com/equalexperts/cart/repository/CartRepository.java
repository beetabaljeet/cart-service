package com.equalexperts.cart.repository;

import com.equalexperts.cart.model.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * The cart's items, stored in an in-memory H2 database through Spring Data JPA.
 * Nothing is kept on disk: the cart lives as long as the application.
 */
public interface CartRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByProduct(String product);

    /** Items in the order they were first added. */
    List<CartItem> findAllByOrderByIdAsc();
}
