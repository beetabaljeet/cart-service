package com.ecommerce.cartservice.product;

import com.ecommerce.cartservice.config.AppProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class CatalogClientConfig {

    /** RestClient for catalog service with short timeouts, so a slow catalog can't hold cart threads. */
    @Bean
    RestClient catalogRestClient(RestClient.Builder builder, AppProperties properties) {
        AppProperties.Catalog catalog = properties.catalog();
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(catalog.connectTimeout())
                .withReadTimeout(catalog.readTimeout());
        return builder
                .baseUrl(catalog.baseUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .build();
    }
}
