package demo.orders;

import java.util.List;

public record OrderRequest(String clientReference, List<Item> items) {
    public record Item(Long productId, int quantity) {
    }
}
