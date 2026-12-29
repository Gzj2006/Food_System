package io.github.gzj2006.waimai.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record Checkout(
        @Positive long storeId,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Line> items,
        @NotNull @PositiveOrZero Long deliveryFeeFen,
        @NotNull @Valid Shipping shipping,
        @Size(max = 200) String note
) {
    public record Line(@Positive long dishId, @Min(1) @Max(99) int quantity,
                       @NotNull @PositiveOrZero Long priceFen) {}

    public record Shipping(@NotBlank @Size(max = 40) String recipient,
                           @NotBlank @Pattern(regexp = "[0-9+() -]{6,24}") String phone,
                           @NotBlank @Size(max = 200) String address) {}
}
