# cart-service

Spring Boot 3.5, Java 21. Holds the carts of guests and logged-in customers in Redis, prices them with catalog's
current prices, and hands the customer's cart to order service at checkout.

> This branch is the cart service of the microservice design, next to
> [order-service](https://github.com/beetabaljeet/order-service),
> [catalog-service](https://github.com/beetabaljeet/catalog-service) and customer-service.
> The `main` branch is still the Equal Experts take-home version (one in-memory cart, prices from the
> Equal Experts price API) and is left as it is.

## Where it sits in the design

```
App ─▶ CDN + WAF ─▶ API gateway ─▶ cart-service (3 pods on EKS)
        /cart routes are public;    │
        a token, when sent, is      ├─ Redis (ElastiCache): cart:guest:{guestId}, cart:user:{userId},
        checked against Keycloak    │                       cart:product:{id} (copy of catalog's prices and stock)
                                    ├─ catalog-service GET /products/{id}, only when the copy has no entry
                                    └─ Kafka: item.updated ◀ catalog (keeps the copy fresh)
                                              order.confirmed ◀ order (takes bought items out)
order-service ── GET /cart with the customer's token at checkout ──▶ cart-service
```

- **Keycloak tokens.** When a request brings a token, the service checks it as an OAuth2 resource server for
  Keycloak realm `shop` (`KEYCLOAK_ISSUER_URI`, default `http://localhost:8180/realms/shop`): RS256 signature with
  the realm's public keys, expiry, and an `iss` equal to that address. The api-gateway and the other services check
  the same realm, so one Keycloak token works through the whole flow.
- **Guests and customers.** Cart routes are public, so people can fill a cart before they log in. With a valid
  access token the cart is the customer's (`cart:user:{sub}`, the same id customer and order services use).
  Without one, the `guestId` cookie picks the guest cart (`cart:guest:{guestId}`). A guest's first change makes
  the cookie: a random UUID made by the service, HttpOnly, Secure, SameSite=Lax, 7 days. A cookie value that isn't
  a UUID is ignored. A token that is sent but invalid or expired gets 401, so the app refreshes it instead of
  quietly showing the guest cart.
- **Merge after login.** The app calls `POST /cart/merge` with the new token and the cookie. The guest cart moves
  into the customer's cart, quantities of items in both are added, the guest cart is deleted and the cookie is
  removed. A second call changes nothing.
- **Redis only.** A cart stores item ids and quantities, never prices. Every change is one Lua script, so the 3 pods
  can change one cart at the same moment without losing an update. Guest carts expire 7 days after their last
  change, customer carts after 30.
- **Prices and stock from catalog.** Every read prices the cart from `cart:product:{id}`, kept fresh by catalog's
  `item.updated`, so the cart always shows catalog's current price and order service checks out at it. An item with
  no copy yet is read once from catalog's public `GET /products/{id}`. Adding more than catalog last reported in
  stock is refused (409), but that is a hint: catalog's reservation at checkout is the real check.
- **After the order.** `order.confirmed` subtracts what was bought from the customer's cart, once per event.
- **Kubernetes.** 3 pods, Actuator liveness and readiness probes; readiness includes Redis.

Event payloads: [docs/event-contracts.md](docs/event-contracts.md).

## API

| Method | Path | Who | Result |
|---|---|---|---|
| GET | `/cart` | guest or customer | 200, the cart priced now (empty for a guest without a cookie) |
| POST | `/cart/items` `{"product":"cornflakes","quantity":2}` | guest or customer | 201, adds to the line |
| PUT | `/cart/items/{product}` `{"quantity":3}` | guest or customer | 200, sets the quantity; 0 removes the line |
| DELETE | `/cart/items/{product}` | guest or customer | 200, removes the line |
| DELETE | `/cart` | guest or customer | 204, empties the cart |
| POST | `/cart/merge` | customer (token) | 200, guest cart moved into the customer's |
| GET | `/actuator/health/liveness`, `/readiness` | anyone | Kubernetes probes |

```json
{"items":[{"product":"cornflakes","title":"Corn Flakes","unitPrice":2.52,"quantity":2,"availableQuantity":100,"stockStatus":"IN_STOCK"},
          {"product":"weetabix","title":"Weetabix","unitPrice":9.98,"quantity":1,"availableQuantity":3,"stockStatus":"LOW_STOCK"}],
 "unavailableItems":[],"subtotal":15.02,"tax":1.88,"total":16.90}
```

Items catalog no longer sells are listed under `unavailableItems` and left out of the totals, so checkout never
orders them. Errors are problem details: 400 bad body or product id, 401 bad token (or no token on merge),
404 product unknown or no longer sold, 409 more than catalog has, 422 over 99 of one item or 50 lines,
503 Redis or catalog unavailable.

## Totals

As in the original cart: money is `BigDecimal`, tax is 12.5% of the subtotal, amounts are rounded up
(`RoundingMode.CEILING`) to 2 decimal places, and the total is the rounded subtotal plus the rounded tax.
2 x cornflakes @ 2.52 + 1 x weetabix @ 9.98 gives 15.02, 1.88 and 16.90.

## Run it locally

```bash
docker compose up -d                                   # Redis :6381, Kafka :9092
mvn spring-boot:run -Dspring-boot.run.profiles=local   # port 8080
```

If order-service's or catalog-service's containers already run Kafka on 9092, start only `docker compose up -d redis`.
Run catalog-service locally too (port 8082): its local profile loads the five cereals and cart service reads them
from it. Ports across the services: cart 8080, customer 8081, catalog 8082, order 8084.

Tokens come from Keycloak, realm `shop` on http://localhost:8180, the same one the api-gateway uses (start it as
the api-gateway README says; its `keycloak/shop-realm.json` has the users `customer1` and `admin1`). The service
reads Keycloak's keys on the first request that brings a token, so it starts even when Keycloak isn't up yet; until
it is, calls with a token get 401 and guest calls still work. The `local` profile no longer accepts the old shared
HS256 test token; it only makes the cookie non-Secure for plain http and turns on debug logs. Never use it in EKS.

`postman/collection-api.json` keeps the guest cookie between requests and, for the customer folder, gets
`customer1`'s token from Keycloak itself (password grant, local testing only). Set `cartBaseUrl` to
http://localhost:8090 to go through the api-gateway instead.

If this service runs inside Docker or Kubernetes and reaches Keycloak by another name than the one in the tokens'
`iss`, keep `KEYCLOAK_ISSUER_URI` as the public address and also set
`SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWKSETURI` to the realm's certs URL by the inside name, for example
`http://keycloak:8080/realms/shop/protocol/openid-connect/certs`.

## Tests

```bash
mvn test      # unit and web tests, no Docker needed
mvn verify    # also CartFlowIT: real Redis and Kafka through Testcontainers (needs Docker)
```

`mvn test` needs no Keycloak either. `TestTokens` signs RS256 tokens shaped like Keycloak's (`iss`, `sub`,
`realm_access.roles`, `scope`) with a key made for the test run, and `TestJwtDecoderConfig` trusts only that key and
the realm's issuer. `KeycloakTokenTest` sends them through the real security chain: a guest with only the cookie, a
customer token picking `cart:user:{sub}` and merging, and 401 for expired, forged, other-realm and old HS256 tokens.

CartFlowIT covers pricing from `item.updated` and following a price change, an older event being ignored, the
guest cookie and expiry, merging after login, `order.confirmed` taking bought items out once even when delivered
twice, 40 adds at once losing nothing, reading an item from catalog before its first `item.updated`, an item
catalog stops selling, and a malformed event going to the DLT.

## Kubernetes

`k8s/` has the Deployment (3 replicas spread over zones, startup, liveness and readiness probes on Actuator,
preStop delay and graceful shutdown), ClusterIP Service, HPA, PodDisruptionBudget, ConfigMap and an example Secret.
Redis is ElastiCache outside the cluster. Build the image with
`mvn clean package && docker build -t cart-service:1.0.0 .`.

## Configuration

| Env var | Default |
|---|---|
| `SERVER_PORT` | 8080 |
| `REDIS_HOST`, `REDIS_PORT` | localhost, 6379 |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 |
| `KEYCLOAK_ISSUER_URI` | http://localhost:8180/realms/shop |
| `CATALOG_SERVICE_URL` | http://catalog-service |
| `GUEST_CART_TTL`, `USER_CART_TTL` | 7d, 30d |
| `MAX_QUANTITY_PER_ITEM`, `MAX_CART_ITEMS` | 99, 50 |
| `GUEST_COOKIE_NAME`, `GUEST_COOKIE_SECURE`, `GUEST_COOKIE_SAME_SITE` | guestId, true, Lax |
| `LOW_STOCK_THRESHOLD` | 5 |
| `ITEM_UPDATED_TOPIC`, `ORDER_CONFIRMED_TOPIC` | item.updated, order.confirmed |

## Known limits

- The merge and `order.confirmed` scripts touch two Redis keys, which works on ElastiCache with cluster mode off
  (one primary and replicas). With cluster mode on, the keys would need a shared hash tag.
- The price copy fills up as `item.updated` events arrive. Items that haven't changed since cart service started
  on an empty Redis are read from catalog one at a time on first use; a bulk load at startup is a next step.
- Cart service doesn't read `customer.updated`, so a customer blocked in customer service can still use a cart.
- One currency is assumed.
