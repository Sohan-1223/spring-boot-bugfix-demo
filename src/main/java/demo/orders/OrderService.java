package demo.orders;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final ProductRepository products;

    public OrderService(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    @Transactional
    public OrderResponse place(OrderRequest request) {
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
        return OrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list() {
        return orders.findAll().stream().map(OrderResponse::from).toList();
    }
}
