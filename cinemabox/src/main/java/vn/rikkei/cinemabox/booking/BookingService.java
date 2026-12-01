package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Điều phối đồng thời theo từng suất chiếu (per-showtime ReentrantLock) bên ngoài transaction,
 * kết hợp khoá bi quan (PESSIMISTIC_WRITE) và ràng buộc CSDL bên trong BookingTransactionService.
 */
@Service
public class BookingService {

    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final BookingRepository bookingRepository;
    private final BookingTransactionService bookingTransactionService;

    public BookingService(
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository,
            BookingRepository bookingRepository,
            BookingTransactionService bookingTransactionService) {
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.bookingRepository = bookingRepository;
        this.bookingTransactionService = bookingTransactionService;
    }

    public BookingResponse create(CreateBookingRequest req) {
        if (!customerRepository.existsById(req.customerId())) {
            throw new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId());
        }
        if (!showtimeRepository.existsById(req.showtimeId())) {
            throw new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId());
        }

        ReentrantLock lock = showtimeLocks.computeIfAbsent(req.showtimeId(), id -> new ReentrantLock(true));
        lock.lock();
        try {
            return bookingTransactionService.createInTransaction(req);
        } finally {
            lock.unlock();
        }
    }

    public BookingResponse cancel(Long bookingId) {
        Long showtimeId = bookingRepository.findShowtimeIdById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));

        ReentrantLock lock = showtimeLocks.computeIfAbsent(showtimeId, id -> new ReentrantLock(true));
        lock.lock();
        try {
            return bookingTransactionService.cancelInTransaction(bookingId);
        } finally {
            lock.unlock();
        }
    }
}

