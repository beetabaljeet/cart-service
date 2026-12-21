# Cart service event contracts

Cart service only reads events; it publishes none, so it has no outbox. Both topics are delivered at least once,
so both consumers are idempotent. Events that aren't JSON or lack a required field go straight to
`<topic>.DLT`. Other failures (for example Redis down) are retried 1s, 2s, 4s, 8s, then go to the DLT.

## `item.updated` — published by catalog service

Full contract in catalog service's `docs/event-contracts.md`. Keyed by `catalogItemId`, sent after every change to
an item: a new item, a price or detail change, an admin stock change, a reservation and a release.

```json
{
  "eventId": "…", "eventType": "ItemUpdated", "occurredAt": "…",
  "catalogItemId": "weetabix",
  "title": "Weetabix",
  "category": "cereal",
  "price": 9.98,
  "availableQuantity": 2,
  "active": true,
  "version": 7
}
```

Cart service needs `catalogItemId`, `price` and `version`, and stores the item at `cart:product:{id}` in Redis.
It keeps the highest `version` it has seen, in one Lua step, so a repeated or late event changes nothing and no
list of handled event ids is needed. `active: false` keeps the line in customers' carts but moves it to
`unavailableItems`, out of the totals, so checkout never orders it.

When the copy has no entry for an item (for example on an empty Redis), cart service reads catalog's public
`GET /products/{id}` once and keeps that answer for 10 minutes with version -1, so the next `item.updated` always
replaces it.

## `order.confirmed` — published by order service

Full contract in order service's `docs/event-contracts.md`. Sent when catalog has reserved the stock.

```json
{
  "eventId": "…", "eventType": "OrderConfirmed", "occurredAt": "…",
  "orderId": "6f1e…",
  "customerId": "cust-42",
  "items": [ { "catalogItemId": "cornflakes", "quantity": 2, "unitPrice": 2.52 } ]
}
```

Cart service needs `eventId`, `customerId` and `items[].catalogItemId` and `items[].quantity`. It subtracts each
bought quantity from `cart:user:{customerId}` and removes lines that reach 0. It subtracts rather than deletes, so
an item the customer added again after checking out stays. The event id is saved at `cart:processed:{eventId}`
(7 days) in the same Lua step, so a redelivered event isn't subtracted twice.

## GET /cart — read by order service at checkout

Not an event, but the other contract cart service keeps. Order service calls it with the customer's own token and
reads `items[].product`, `title`, `unitPrice`, `quantity` and the totals. The other fields are extra and ignored by it.

```json
{
  "items": [
    { "product": "cornflakes", "title": "Corn Flakes", "unitPrice": 2.52, "quantity": 2,
      "availableQuantity": 100, "stockStatus": "IN_STOCK" }
  ],
  "unavailableItems": [],
  "subtotal": 5.04, "tax": 0.63, "total": 5.67
}
```
