package demo.orders;

import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final OrderCreator creator;

    public OrderService(OrderRepository orders, OrderCreator creator) {
        this.orders = orders;
        this.creator = creator;
    }

    /** Safe to retry: the same clientReference always returns the same order. */
    public OrderResponse place(OrderRequest request) {
        Optional<OrderResponse> existing = find(request.clientReference());
        if (existing.isPresent()) {
            return existing.get();
        }
        try {
            return creator.create(request);
        } catch (DataIntegrityViolationException | OutOfStockException e) {
            // A simultaneous retry may have won the race, possibly taking the last item.
            return find(request.clientReference()).orElseThrow(() -> e);
        }
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list() {
        return orders.findAllWithItems().stream().map(OrderResponse::from).toList();
    }

    private Optional<OrderResponse> find(String reference) {
        return orders.findByReference(reference).map(OrderResponse::from);
    }
}
