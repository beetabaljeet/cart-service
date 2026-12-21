package com.ecommerce.cartservice.product;

import com.ecommerce.cartservice.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Where cart service gets prices and stock: the local copy kept fresh by catalog's item.updated, and catalog's
 * GET /products/{id} for an item the copy doesn't have yet.
 */
@Service
public class ProductCatalog {

    private static final Logger log = LoggerFactory.getLogger(ProductCatalog.class);

    private final ProductCopyRepository copies;
    private final CatalogClient catalogClient;
    private final AppProperties.Catalog settings;

    public ProductCatalog(ProductCopyRepository copies, CatalogClient catalogClient, AppProperties properties) {
        this.copies = copies;
        this.catalogClient = catalogClient;
        this.settings = properties.catalog();
    }

    /** The items catalog knows, by id. Unknown ids are left out. */
    public Map<String, ProductCopy> findAll(Collection<String> ids) {
        Map<String, ProductCopy> found = copies.findAll(ids);
        Set<String> missing = new LinkedHashSet<>(ids);
        missing.removeAll(found.keySet());
        for (String id : missing) {
            catalogClient.getProduct(id).ifPresent(copy -> {
                log.debug("No local copy of {}, read it from catalog", id);
                copies.saveFallback(copy, settings.fallbackTtl());
                found.put(id, copy);
            });
        }
        return found;
    }

    public Optional<ProductCopy> find(String id) {
        return Optional.ofNullable(findAll(Set.of(id)).get(id));
    }

    /** From item.updated. Returns false when the copy already had this version or a newer one. */
    public boolean update(ProductCopy copy) {
        return copies.saveIfNewer(copy);
    }
}
