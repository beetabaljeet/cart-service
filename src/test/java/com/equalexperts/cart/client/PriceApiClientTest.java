package com.equalexperts.cart.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PriceApiClientTest {

    private static final String BASE_URL = "https://equalexperts.github.io/backend-take-home-test-data";

    private MockRestServiceServer server;
    private PriceApiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PriceApiClient(builder, BASE_URL);
    }

    @Test
    void getsTitleAndPrice() {
        server.expect(requestTo(BASE_URL + "/cornflakes.json"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"title\": \"Corn Flakes\", \"price\": 2.52}", MediaType.APPLICATION_JSON));

        Product product = client.getProduct("cornflakes");

        assertThat(product).isEqualTo(new Product("Corn Flakes", new BigDecimal("2.52")));
        server.verify();
    }

    @Test
    void notFoundBecomesProductNotFound() {
        server.expect(requestTo(BASE_URL + "/granola.json")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.getProduct("granola")).isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void serverErrorIsPassedOn() {
        server.expect(requestTo(BASE_URL + "/cornflakes.json")).andRespond(withServerError());

        assertThatThrownBy(() -> client.getProduct("cornflakes")).isInstanceOf(RestClientException.class);
    }

    @Test
    void responseWithoutAPriceIsAnError() {
        server.expect(requestTo(BASE_URL + "/cornflakes.json"))
                .andRespond(withSuccess("{\"title\": \"Corn Flakes\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getProduct("cornflakes")).isInstanceOf(RestClientException.class);
    }

    @Test
    void rejectsNamesThatAreNotPlainLowercaseWords() {
        assertThatThrownBy(() -> client.getProduct("../secret")).isInstanceOf(ProductNotFoundException.class);
        assertThatThrownBy(() -> client.getProduct("")).isInstanceOf(ProductNotFoundException.class);
        assertThatThrownBy(() -> client.getProduct(null)).isInstanceOf(ProductNotFoundException.class);
        server.verify(); // no request was made
    }
}
