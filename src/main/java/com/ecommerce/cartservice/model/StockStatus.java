package com.ecommerce.cartservice.model;

/** Stock hint shown on each cart line, worked out the same way as in catalog. The real check is catalog's reservation. */
public enum StockStatus {
    IN_STOCK, LOW_STOCK, OUT_OF_STOCK, UNAVAILABLE;

    public static StockStatus of(int available, boolean active, int lowStockThreshold) {
        if (!active) {
            return UNAVAILABLE;
        }
        if (available <= 0) {
            return OUT_OF_STOCK;
        }
        return available <= lowStockThreshold ? LOW_STOCK : IN_STOCK;
    }
}
