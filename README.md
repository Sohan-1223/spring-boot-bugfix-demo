# Spring Boot bug-fix demo

A small orders API with four common production bugs, the tests that reproduce them, and a separate commit for each fix.

This is a personal demo. The bugs were planted on purpose, and it contains no client or employer code.

| # | What users see | Cause | Fix |
|---|---|---|---|
| 1 | An order for -5 items succeeds and *adds* stock; an unknown product returns a 500 | No validation or error mapping | Bean Validation, plus 400, 404 and 409 responses |
| 2 | 20 people buy the last 5 items | Stock is read, checked and written in separate steps | One conditional `UPDATE` |
| 3 | A retry after a timeout creates a second order | `clientReference` is stored but never checked | Unique constraint, returning the original order |
| 4 | The order list gets slower as orders grow | N+1 queries | One fetch-join query |

## Run it

Needs Java 17+ and Maven.

    mvn test
    mvn spring-boot:run

    curl -X POST localhost:8080/orders -H 'Content-Type: application/json' \
      -d '{"clientReference":"A-1","items":[{"productId":1,"quantity":2}]}'
    curl localhost:8080/orders

## See the bugs fail first

    git log --oneline --reverse
    git checkout <commit "Add tests that reproduce the four bugs">
    mvn test          # the bug tests should fail here
    git checkout main
    mvn test          # all tests should pass here

The two simultaneous-request tests depend on thread timing, so on the buggy commit they could occasionally pass.

## Bug 2 in detail

Before: two requests can both read `stock = 1`, and both succeed.

```java
if (product.getStock() < item.quantity()) {
    throw new OutOfStockException(item.productId());
}
product.setStock(product.getStock() - item.quantity());
```

After: the database checks and reduces stock in one statement.

```java
@Query("update Product p set p.stock = p.stock - :quantity where p.id = :id and p.stock >= :quantity")
int reserve(@Param("id") Long id, @Param("quantity") int quantity);
```

## Left out on purpose

- No login or paging. A real order list needs both.
- Reusing a `clientReference` with different items returns the original order. A real API might reject it.
- It uses in-memory H2. Locking should be tested again on the real database.
