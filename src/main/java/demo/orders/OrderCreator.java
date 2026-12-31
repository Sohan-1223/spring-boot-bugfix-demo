package demo.orders;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A separate bean, so a failed attempt rolls back fully before OrderService looks for the original. */
@Component
class OrderCreator {
    private final OrderRepository orders;
    private final ProductRepository products;

    OrderCreator(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    @Transactional
    public OrderResponse create(OrderRequest request) {
        PurchaseOrder order = new PurchaseOrder(request.clientReference());
        // Always lock products in the same order, so two orders cannot deadlock each other.
        List<OrderRequest.Item> items = request.items().stream()
                .sorted(Comparator.comparing(OrderRequest.Item::productId))
                .toList();
        for (OrderRequest.Item item : items) {
            Product product = products.findById(item.productId())
                    .orElseThrow(() -> new ProductNotFoundException(item.productId()));
            if (products.reserve(item.productId(), item.quantity()) == 0) {
                throw new OutOfStockException(item.productId());
            }
            order.addItem(product, item.quantity());
        }
        return OrderResponse.from(orders.saveAndFlush(order));
    }
}
