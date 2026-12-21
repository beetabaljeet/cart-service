package com.ecommerce.cartservice.product;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The local copy of catalog's items in Redis, one JSON value per item at cart:product:{id}. Every pod reads the
 * same copy, so it is filled once from item.updated, not once per pod.
 */
@Repository
public class ProductCopyRepository {

    static final String KEY_PREFIX = "cart:product:";

    /** Saves the copy only if its version is higher than the one already there, in one step. */
    private static final RedisScript<Long> SAVE_IF_NEWER =
            RedisScript.of(new ClassPathResource("scripts/save-product-if-newer.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public ProductCopyRepository(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public Map<String, ProductCopy> findAll(Collection<String> ids) {
        List<String> idList = new ArrayList<>(ids);
        Map<String, ProductCopy> found = new HashMap<>();
        if (idList.isEmpty()) {
            return found;
        }
        List<String> values = redis.opsForValue().multiGet(idList.stream().map(ProductCopyRepository::key).toList());
        for (int i = 0; i < idList.size(); i++) {
            String json = values == null ? null : values.get(i);
            if (json != null) {
                found.put(idList.get(i), read(json));
            }
        }
        return found;
    }

    /** From item.updated: replaces an older copy, keeps no expiry. Returns false if the copy there is as new or newer. */
    public boolean saveIfNewer(ProductCopy copy) {
        Long saved = redis.execute(SAVE_IF_NEWER, List.of(key(copy.id())), write(copy), Long.toString(copy.version()));
        return saved != null && saved == 1L;
    }

    /** From catalog's GET /products/{id}: stored only if there is no copy yet, and only for a while. */
    public void saveFallback(ProductCopy copy, Duration ttl) {
        redis.opsForValue().setIfAbsent(key(copy.id()), write(copy), ttl);
    }

    static String key(String id) {
        return KEY_PREFIX + id;
    }

    private String write(ProductCopy copy) {
        try {
            return objectMapper.writeValueAsString(copy);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ProductCopy read(String json) {
        try {
            return objectMapper.readValue(json, ProductCopy.class);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }
}
