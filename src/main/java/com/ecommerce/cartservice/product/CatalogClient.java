package com.ecommerce.cartservice.product;

import com.ecommerce.cartservice.config.CorrelationIdFilter;
import com.ecommerce.cartservice.exception.CatalogUnavailableException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Reads one item from catalog's public GET /products/{id} (no token needed). Only used when the local copy has no
 * entry yet, for example right after cart service starts on an empty Redis. Short timeouts, so a slow catalog
 * can't hold cart threads.
 */
@Component
public class CatalogClient {

    private final RestClient restClient;

    public CatalogClient(@Qualifier("catalogRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /** The item, or empty when catalog answers 404 (unknown or no longer sold). */
    public Optional<ProductCopy> getProduct(String id) {
        try {
            CatalogProduct product = restClient.get()
                    .uri("/products/{id}", id)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(h -> {
                        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                        if (correlationId != null) {
                            h.set(CorrelationIdFilter.HEADER, correlationId);
                        }
                    })
                    .retrieve()
                    .body(CatalogProduct.class);
            if (product == null || product.price() == null) {
                throw new CatalogUnavailableException("Catalog returned no price for " + id, null);
            }
            return Optional.of(new ProductCopy(id, product.title(), product.price(), product.availableQuantity(),
                    true, ProductCopy.FROM_CATALOG_READ));
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                return Optional.empty();
            }
            throw new CatalogUnavailableException("Catalog refused the request for " + id, e);
        } catch (RestClientException e) {
            throw new CatalogUnavailableException("Could not read " + id + " from catalog service", e);
        }
    }

    /** Catalog's GET /products/{id} answer. Catalog answers 404 for items it no longer sells, so these are active. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record CatalogProduct(String id, String title, BigDecimal price, int availableQuantity) {
    }
}
