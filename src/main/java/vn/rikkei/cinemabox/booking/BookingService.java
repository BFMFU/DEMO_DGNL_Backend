package vn.rikkei.cinemabox.booking;

import java.math.BigInteger;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ApiException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentFailedException;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
public class BookingService {

    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository, CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository, PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + request.customerId()));
        Showtime showtime = lockShowtime(request.showtimeId());
        int quantity = request.quantity();
        if (showtime.getAvailableSeats() < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_ENOUGH_SEATS", "Suất chiếu không đủ ghế");
        }

        long amount = totalAmount(showtime.getPrice(), quantity, customer.getMemberLevel());
        showtime.setAvailableSeats(showtime.getAvailableSeats() - quantity);
        String paymentRef = paymentGateway.charge(customer.getId(), amount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(amount);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);
        return BookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Chỉ có thể huỷ vé đã xác nhận");
        }

        Showtime showtime = lockShowtime(booking.getShowtime().getId());
        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus(CANCELLED);
        return BookingResponse.from(booking);
    }

    private Showtime lockShowtime(Long id) {
        return showtimeRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + id));
    }

    private long totalAmount(long price, int quantity, String memberLevel) {
        BigInteger amount = BigInteger.valueOf(price).multiply(BigInteger.valueOf(quantity));
        if ("GOLD".equals(memberLevel)) {
            amount = amount.multiply(BigInteger.valueOf(9)).divide(BigInteger.TEN);
        }
        try {
            return amount.longValueExact();
        } catch (ArithmeticException ex) {
            throw new PaymentFailedException("Số tiền vượt phạm vi thanh toán");
        }
    }
}
