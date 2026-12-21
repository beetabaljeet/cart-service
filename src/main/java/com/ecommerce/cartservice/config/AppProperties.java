package com.ecommerce.cartservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** Settings under the "app" prefix in application.yml. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(@DefaultValue Cart cart, @DefaultValue GuestCookie guestCookie,
                            @DefaultValue Catalog catalog, @DefaultValue Events events,
                            @DefaultValue Topics topics) {

    /**
     * Guest carts (cart:guest:{guestId}) expire after guestTtl without a change, customer carts
     * (cart:user:{userId}) after userTtl. Every change starts the time again.
     */
    public record Cart(@DefaultValue("7d") Duration guestTtl,
                       @DefaultValue("30d") Duration userTtl,
                       @DefaultValue("99") int maxQuantityPerItem,
                       @DefaultValue("50") int maxItems,
                       @DefaultValue("5") int lowStockThreshold) {
    }

    /** The cookie that holds a guest's cart id. HttpOnly always; Secure everywhere but the local profile. */
    public record GuestCookie(@DefaultValue("guestId") String name,
                              @DefaultValue("true") boolean secure,
                              @DefaultValue("Lax") String sameSite) {
    }

    /** Catalog's public GET /products/{id}, used when the local copy has no entry for an item yet. */
    public record Catalog(@DefaultValue("http://catalog-service") String baseUrl,
                          @DefaultValue("500ms") Duration connectTimeout,
                          @DefaultValue("1s") Duration readTimeout,
                          @DefaultValue("10m") Duration fallbackTtl) {
    }

    /** How long the id of a handled order.confirmed event is kept, so a redelivery isn't applied twice. */
    public record Events(@DefaultValue("7d") Duration processedTtl) {
    }

    public record Topics(@DefaultValue("item.updated") String itemUpdated,
                         @DefaultValue("order.confirmed") String orderConfirmed) {
    }
}
