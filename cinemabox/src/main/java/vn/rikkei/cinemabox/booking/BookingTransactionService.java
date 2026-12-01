package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Tầng thực thi transaction cho nghiệp vụ đặt vé và huỷ vé.
 * Tách thành bean riêng để đảm bảo proxy @Transactional hoạt động đúng và
 * khoá ở BookingService chỉ được giải phóng SAU KHI transaction đã commit/rollback.
 */
@Service
public class BookingTransactionService {

    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGateway paymentGateway;

    public BookingTransactionService(
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository,
            BookingRepository bookingRepository,
            PaymentGateway paymentGateway) {
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.bookingRepository = bookingRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional(rollbackFor = Exception.class)
    public BookingResponse createInTransaction(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));
        Showtime showtime = showtimeRepository.findByIdForUpdate(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        int quantity = req.quantity();
        if (showtime.getAvailableSeats() < quantity) {
            throw new NotEnoughSeatsException(
                    "Suất chiếu id=" + showtime.getId() + " chỉ còn " + showtime.getAvailableSeats() + " ghế trống");
        }

        long subtotal = Math.multiplyExact(showtime.getPrice(), (long) quantity);
        long totalAmount = "GOLD".equals(customer.getMemberLevel())
                ? (subtotal * 95L) / 100L
                : subtotal;

        showtime.setAvailableSeats(showtime.getAvailableSeats() - quantity);
        showtimeRepository.saveAndFlush(showtime);

        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(totalAmount);
        booking.setStatus("CONFIRMED");
        booking.setPaymentRef(paymentRef);

        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public BookingResponse cancelInTransaction(Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));

        if (!"CONFIRMED".equals(booking.getStatus())) {
            throw new InvalidStateException(
                    "Chỉ được huỷ vé ở trạng thái CONFIRMED (hiện tại: " + booking.getStatus() + ")");
        }

        Long showtimeId = booking.getShowtime().getId();
        Showtime showtime = showtimeRepository.findByIdForUpdate(showtimeId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + showtimeId));

        booking.setStatus("CANCELLED");
        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());

        showtimeRepository.saveAndFlush(showtime);
        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }
}

