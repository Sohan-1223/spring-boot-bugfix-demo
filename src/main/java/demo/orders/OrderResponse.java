package demo.orders;

import java.math.BigDecimal;
import java.util.List;

public record OrderResponse(Long id, String clientReference, BigDecimal total, List<Line> items) {
    public record Line(String product, int quantity, BigDecimal unitPrice) {
    }

    static OrderResponse from(PurchaseOrder order) {
        List<Line> lines = order.getItems().stream()
                .map(i -> new Line(i.getProduct().getName(), i.getQuantity(), i.getUnitPrice()))
                .toList();
        BigDecimal total = lines.stream()
                .map(l -> l.unitPrice().multiply(BigDecimal.valueOf(l.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new OrderResponse(order.getId(), order.getClientReference(), total, lines);
    }
}
