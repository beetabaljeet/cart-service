package com.ecommerce.cartservice.controller;

import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.identity.CartOwnerResolver;
import com.ecommerce.cartservice.identity.GuestCookies;
import com.ecommerce.cartservice.model.Cart;
import com.ecommerce.cartservice.service.CartService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The cart of whoever calls: the customer when the request has a valid access token, otherwise the guest whose
 * guestId cookie it carries. A guest's first change makes the cookie.
 */
@RestController
@RequestMapping("/cart")
@Validated
public class CartController {

    /** Catalog item ids: letters, digits, '.', '_' or '-', as catalog service allows. */
    static final String PRODUCT_ID = "[A-Za-z0-9._-]{1,100}";

    private final CartService cartService;
    private final CartOwnerResolver owners;
    private final GuestCookies guestCookies;

    public CartController(CartService cartService, CartOwnerResolver owners, GuestCookies guestCookies) {
        this.cartService = cartService;
        this.owners = owners;
        this.guestCookies = guestCookies;
    }

    @GetMapping
    public Cart getCart(Authentication authentication, HttpServletRequest request) {
        return owners.find(authentication, request).map(cartService::getCart).orElseGet(Cart::empty);
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public Cart addItem(@Valid @RequestBody AddItemRequest body, Authentication authentication,
                        HttpServletRequest request, HttpServletResponse response) {
        CartOwner owner = owners.resolveForChange(authentication, request, response);
        return cartService.addItem(owner, body.product(), body.quantity());
    }

    @PutMapping("/items/{product}")
    public Cart setQuantity(@PathVariable @Pattern(regexp = PRODUCT_ID) String product,
                            @Valid @RequestBody UpdateQuantityRequest body, Authentication authentication,
                            HttpServletRequest request, HttpServletResponse response) {
        CartOwner owner = owners.resolveForChange(authentication, request, response);
        return cartService.setQuantity(owner, product, body.quantity());
    }

    @DeleteMapping("/items/{product}")
    public Cart removeItem(@PathVariable @Pattern(regexp = PRODUCT_ID) String product, Authentication authentication,
                           HttpServletRequest request) {
        return owners.find(authentication, request)
                .map(owner -> cartService.removeItem(owner, product))
                .orElseGet(Cart::empty);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(Authentication authentication, HttpServletRequest request) {
        owners.find(authentication, request).ifPresent(cartService::clear);
    }

    /**
     * Called by the app right after login, with the new token and the guestId cookie. Moves the guest cart into the
     * customer's cart and removes the cookie. Safe to call again.
     */
    @PostMapping("/merge")
    public Cart merge(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        String userId = CartOwnerResolver.userId(authentication)
                .orElseThrow(() -> new IllegalArgumentException("Merging needs a customer token"));
        String guestId = guestCookies.read(request).orElse(null);
        Cart cart = cartService.merge(userId, guestId);
        if (guestId != null) {
            guestCookies.clear(response);
        }
        return cart;
    }
}
