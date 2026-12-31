package demo.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record OrderRequest(
        @NotBlank @Size(max = 64) String clientReference,
        @NotEmpty List<@NotNull @Valid Item> items) {
    public record Item(@NotNull Long productId, @Min(1) int quantity) {
    }
}
