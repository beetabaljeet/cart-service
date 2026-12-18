package com.equalexperts.cart.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** One line in the cart: a product, its unit price and how many of it are in the cart. Stored in the in-memory H2 database. */
@Entity
@Table(name = "cart_item")
public class CartItem {

    /** Generated in insert order, so items can be listed in the order they were first added. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long id;

    @Column(nullable = false, unique = true)
    private String product;

    private String title;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    protected CartItem() {
        // for JPA
    }

    public CartItem(String product, String title, BigDecimal unitPrice, int quantity) {
        this.product = product;
        this.title = title;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    public String getProduct() {
        return product;
    }

    public String getTitle() {
        return title;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public void addQuantity(int extra) {
        quantity += extra;
    }
}
