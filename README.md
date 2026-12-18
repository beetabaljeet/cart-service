# Shopping cart

A basic shopping cart in Java 21 and Spring Boot 3.5. Products are added by name and quantity,
prices come from the Equal Experts price API, and the cart's state (items, subtotal, tax and total)
is always available. The cart's items are kept in an in-memory H2 database through Spring Data JPA.

## Requirements

- Java 21
- Maven 3.9+

## Build and test

```
mvn clean test
```

The tests don't call the real price API: the client is tested against a mocked HTTP server and the
rest of the code against a mocked client. The repository and service tests run against the real
in-memory H2 database, so no database server or Docker is needed.

## Run

```
mvn spring-boot:run
```

The service starts on port 8080 and reads prices from
`https://equalexperts.github.io/backend-take-home-test-data/{product}.json`
(set `price-api.base-url` to point somewhere else).

```
curl -X POST localhost:8080/cart/items -H 'Content-Type: application/json' -d '{"product":"cornflakes","quantity":1}'
curl -X POST localhost:8080/cart/items -H 'Content-Type: application/json' -d '{"product":"cornflakes","quantity":1}'
curl -X POST localhost:8080/cart/items -H 'Content-Type: application/json' -d '{"product":"weetabix","quantity":1}'
curl localhost:8080/cart
```

```json
{"items":[{"product":"cornflakes","title":"Corn Flakes","unitPrice":2.52,"quantity":2},
          {"product":"weetabix","title":"Weetabix","unitPrice":9.98,"quantity":1}],
 "subtotal":15.02,"tax":1.88,"total":16.90}
```

| Method | Path | Body | Result |
|---|---|---|---|
| POST | `/cart/items` | `{"product": "cheerios", "quantity": 1}` | 201 with the cart; 404 for an unknown product; 400 for a missing product or a quantity below 1; 502 if the price API fails |
| GET | `/cart` | | 200 with the cart's items, subtotal, tax and total |
| DELETE | `/cart` | | 204, empties the cart |

Products: `cheerios`, `cornflakes`, `frosties`, `shreddies`, `weetabix`.

## Design

```
controller/  CartController, AddItemRequest, ErrorHandler   HTTP in and out, validation, error codes
service/     CartService                                    adds items, looks up prices, returns the cart
repository/  CartRepository                                 Spring Data JPA repository on in-memory H2
model/       Cart, CartItem                                 CartItem is the JPA entity; Cart does the totals
client/      PriceApiClient, Product                        GET {base-url}/{product}.json
```

- `Cart.of(items)` does all the arithmetic and has no Spring or I/O in it, so it is tested directly.
- `CartService` looks a product's price up once, when it's first added. Adding a product that's
  already in the cart increases its quantity at the price already in the cart.
- `CartRepository` is a Spring Data `JpaRepository` over the `cart_item` table in an in-memory H2
  database (`jdbc:h2:mem:cart`). Hibernate creates the table at startup. The product name is unique,
  and items are listed by their generated id, so they keep the order they were first added.
- `PriceApiClient` uses Spring's `RestClient`. It only accepts plain lowercase names, so input such
  as `../x` never reaches the URL. A 404 becomes `ProductNotFoundException`.
- There is one cart for the whole application, since the assignment doesn't mention users or
  sessions.

## Calculation and rounding

- Money is `BigDecimal`, never `double`.
- Subtotal = sum of unit price x quantity. Tax = 12.5% of the subtotal. Total = subtotal + tax.
- The assignment says totals are "rounded up where required (to two decimal places)", so amounts
  are rounded up (`RoundingMode.CEILING`) to 2 decimal places. With 2-decimal prices only the tax
  ever needs rounding. The total is the rounded subtotal plus the rounded tax.
- Example from the assignment: 2 x cornflakes @ 2.52 + 1 x weetabix @ 9.98 gives subtotal 15.02,
  tax 1.8775 → 1.88, total 16.90 (tested in `CartTest`, `CartServiceTest` and end to end in
  `CartServiceApplicationTest`).
- Assumption: "rounded up" is read literally, so a tax of 0.31375 becomes 0.32. If round-half-up was
  meant it would be 0.31; the assignment's example gives the same result either way. Changing it is
  one line in `Cart.roundUp`.

## Assumptions and tradeoffs

- **REST service.** The assignment asks not to submit a web API. I chose to expose the cart through
  a small Spring REST service with controller, service and repository layers because that is how I'd
  structure it in a real backend. The cart logic itself (`Cart`, `CartService`) doesn't depend on the
  web layer, so it can be used and tested without HTTP, and the controller could be dropped.
- **Price per line.** The price is taken when a product is first added and not refreshed on later
  adds, so a cart line never mixes two prices.
- **In-memory database.** The assignment asks not to add persistent storage. H2 runs inside the
  application's memory, so nothing is written to disk and the cart is gone when the application
  stops, the same lifetime as a plain map. I used it because it gives a real repository layer through
  Spring Data JPA, and the repository can be tested as it runs. A plain `Map` would be simpler; the
  service and the totals code don't depend on which one is used.
- **Concurrency.** `CartService.addItem` is synchronized so two adds of the same product can't lose
  a quantity. It isn't `@Transactional`, so each repository call commits inside the lock and the next
  add always reads the saved quantity. A price lookup holds that lock; fine for one in-memory cart,
  not for many carts or several application instances (that would need optimistic locking with
  `@Version` or an atomic update query).
- **Prices are stored with two decimal places**, as the price API returns them.
- **No retries or caching** of price API calls, to keep it simple. A failure returns 502.
- **Product names** must be one of the lowercase names the price API knows; anything else is a 404.

## AI tool usage

- **Specific use cases:** _[to confirm]_ Claude (Anthropic) was used to generate the code and tests
  from the assignment, to restructure it into controller, service and repository layers, and to draft
  this README.
- **Percentage of code generated by AI:** _[to fill in]_
- **How AI-generated code was reviewed:** _[to confirm]_ I read every class and test, checked the
  totals against the assignment's example by hand (15.02, 1.88, 16.90), checked the rounding rule
  against the assignment's wording, ran `mvn clean test` and tried the endpoints locally with curl.
