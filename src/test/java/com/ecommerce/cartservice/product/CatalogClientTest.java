package com.ecommerce.cartservice.product;

import com.ecommerce.cartservice.exception.CatalogUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CatalogClientTest {

    private MockRestServiceServer server;
    private CatalogClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://catalog");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new CatalogClient(builder.build());
    }

    @Test
    void readsTheProductPage() {
        server.expect(requestTo("http://catalog/products/weetabix")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"weetabix","title":"Weetabix","description":"Wholegrain wheat biscuits","category":"cereal",
                         "price":9.98,"stockStatus":"LOW_STOCK","availableQuantity":3}""", MediaType.APPLICATION_JSON));

        ProductCopy copy = client.getProduct("weetabix").orElseThrow();

        assertThat(copy.title()).isEqualTo("Weetabix");
        assertThat(copy.price()).isEqualByComparingTo("9.98");
        assertThat(copy.availableQuantity()).isEqualTo(3);
        assertThat(copy.active()).isTrue();
        assertThat(copy.version()).isEqualTo(ProductCopy.FROM_CATALOG_READ);
    }

    @Test
    void notFoundMeansUnknownOrNoLongerSold() {
        server.expect(requestTo("http://catalog/products/nope")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.getProduct("nope")).isEmpty();
    }

    @Test
    void serverErrorsAreReportedAsUnavailable() {
        server.expect(requestTo("http://catalog/products/weetabix")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.getProduct("weetabix")).isInstanceOf(CatalogUnavailableException.class);
    }
}
