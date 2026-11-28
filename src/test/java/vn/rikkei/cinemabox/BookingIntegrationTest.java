package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ShowtimeRepository showtimeRepository;
    @Autowired private MovieRepository movieRepository;
    @Autowired private RoomRepository roomRepository;

    @Test
    void thanhToanThatBaiHoanTacDatVe() throws Exception {
        long showtimeId = createShowtime(12, 110_000);

        book(2, showtimeId, 10)
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.path").value("/api/bookings"));

        assertEquals(12, availableSeats(showtimeId));
        assertEquals(0, bookingCount(showtimeId));
    }

    @Test
    void datDongThoiBanDungSoGheConLai() throws Exception {
        long showtimeId = createShowtime(4, 90_000);
        Callable<MvcResult> request = () -> book(2, showtimeId, 1).andReturn();
        List<MvcResult> responses = runTogether(Collections.nCopies(12, request));

        assertEquals(4, countResponses(responses, 201));
        assertEquals(8, countResponses(responses, 409));
        for (MvcResult response : responses) {
            if (response.getResponse().getStatus() == 409) {
                assertEquals("NOT_ENOUGH_SEATS", responseError(response));
            }
        }
        assertEquals(0, availableSeats(showtimeId));
        assertEquals(4, bookingCount(showtimeId));
        assertEquals(4, paidSeats(showtimeId));
    }

    @Test
    void datDongThoiLanThanhToanThatBaiVanGiuDungSoGhe() throws Exception {
        long showtimeId = createShowtime(30, 110_000);
        long otherShowtimeId = createShowtime(1, 90_000);
        List<MvcResult> responses = runTogether(List.of(
                () -> book(1, showtimeId, 10).andReturn(),
                () -> book(2, showtimeId, 10).andReturn(),
                () -> book(3, showtimeId, 10).andReturn(),
                () -> book(2, otherShowtimeId, 1).andReturn(),
                () -> book(2, otherShowtimeId, 1).andReturn()));

        assertEquals(201, responses.get(0).getResponse().getStatus());
        assertEquals(402, responses.get(1).getResponse().getStatus());
        assertEquals("PAYMENT_FAILED", responseError(responses.get(1)));
        assertEquals(201, responses.get(2).getResponse().getStatus());
        assertEquals(1, countResponses(responses.subList(3, 5), 201));
        assertEquals(1, countResponses(responses.subList(3, 5), 409));
        assertEquals(10, availableSeats(showtimeId));
        assertEquals(2, bookingCount(showtimeId));
        assertEquals(20, paidSeats(showtimeId));
        assertEquals(0, availableSeats(otherShowtimeId));
        assertEquals(1, bookingCount(otherShowtimeId));
        assertEquals(1, paidSeats(otherShowtimeId));
    }

    @Test
    void huyDongThoiChiTraGheMotLan() throws Exception {
        long showtimeId = createShowtime(3, 90_003);
        MvcResult result = book(1, showtimeId, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(162_005))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                .andReturn();
        long bookingId = objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
        assertEquals(1, availableSeats(showtimeId));

        Callable<MvcResult> cancel = () -> mvc.perform(post("/api/bookings/{id}/cancel", bookingId)).andReturn();
        List<MvcResult> responses = runTogether(List.of(cancel, cancel));
        assertEquals(1, countResponses(responses, 200));
        assertEquals(1, countResponses(responses, 409));
        for (MvcResult response : responses) {
            if (response.getResponse().getStatus() == 409) {
                assertEquals("INVALID_STATE", responseError(response));
            } else {
                assertEquals("CANCELLED", objectMapper.readTree(response.getResponse().getContentAsByteArray())
                        .get("status").asText());
            }
        }
        assertEquals(3, availableSeats(showtimeId));
        assertEquals("CANCELLED", jdbc.queryForObject("select status from bookings where id = ?", String.class, bookingId));
    }

    @Test
    void coSoDuLieuTuChanSoGheAm() {
        long showtimeId = createShowtime(1, 90_000);

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update showtimes set available_seats = -1 where id = ?", showtimeId));
        assertEquals(1, availableSeats(showtimeId));
    }

    private long createShowtime(int seats, long price) {
        Showtime showtime = new Showtime();
        showtime.setMovie(movieRepository.getReferenceById(1L));
        showtime.setRoom(roomRepository.getReferenceById(1L));
        showtime.setStartTime(LocalDateTime.of(2026, 12, 7, 18, 0));
        showtime.setAvailableSeats(seats);
        showtime.setPrice(price);
        return showtimeRepository.save(showtime).getId();
    }

    private ResultActions book(long customerId, long showtimeId, int quantity) throws Exception {
        return mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": %d, "showtimeId": %d, "quantity": %d}
                        """.formatted(customerId, showtimeId, quantity)));
    }

    private List<MvcResult> runTogether(List<Callable<MvcResult>> requests) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(requests.size());
        CountDownLatch ready = new CountDownLatch(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Callable<MvcResult> request : requests) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return request.call();
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            List<MvcResult> responses = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                responses.add(future.get(20, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            executor.shutdownNow();
        }
    }

    private long countResponses(List<MvcResult> responses, int statusCode) {
        return responses.stream().filter(result -> result.getResponse().getStatus() == statusCode).count();
    }

    private String responseError(MvcResult response) throws Exception {
        return objectMapper.readTree(response.getResponse().getContentAsByteArray()).get("error").asText();
    }

    private int availableSeats(long showtimeId) {
        return jdbc.queryForObject("select available_seats from showtimes where id = ?", Integer.class, showtimeId);
    }

    private int bookingCount(long showtimeId) {
        return jdbc.queryForObject("select count(*) from bookings where showtime_id = ?", Integer.class, showtimeId);
    }

    private int paidSeats(long showtimeId) {
        return jdbc.queryForObject("""
                select coalesce(sum(quantity), 0) from bookings
                where showtime_id = ? and status = 'CONFIRMED' and payment_ref is not null
                """, Integer.class, showtimeId);
    }
}
