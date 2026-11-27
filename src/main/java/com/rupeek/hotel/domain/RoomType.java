package com.rupeek.hotel.domain;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record RoomType(@NotBlank String code, @NotBlank String name, @Min(1) int capacity,
                       @Min(0) int inventory, @NotNull @DecimalMin("0.01") BigDecimal pricePerNight) { }
