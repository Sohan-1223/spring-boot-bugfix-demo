package demo.orders;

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
        for (OrderRequest.Item item : request.items()) {
            Product product = products.findById(item.productId())
                    .orElseThrow(() -> new ProductNotFoundException(item.productId()));
            if (product.getStock() < item.quantity()) {
                throw new OutOfStockException(item.productId());
            }
            product.setStock(product.getStock() - item.quantity());
            order.addItem(product, item.quantity());
        }
        return OrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list() {
        return orders.findAll().stream().map(OrderResponse::from).toList();
    }
}
