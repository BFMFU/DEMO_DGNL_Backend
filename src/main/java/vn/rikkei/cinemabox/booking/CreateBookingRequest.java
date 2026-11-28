package vn.rikkei.cinemabox.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CreateBookingRequest(
        @NotNull(message = "Cần cung cấp mã khách hàng") Long customerId,
        @NotNull(message = "Cần cung cấp mã suất chiếu") Long showtimeId,
        @NotNull(message = "Cần cung cấp số lượng vé")
        @Min(value = 1, message = "Số lượng vé tối thiểu là 1")
        @Max(value = 10, message = "Số lượng vé tối đa là 10")
        Integer quantity) {
}
