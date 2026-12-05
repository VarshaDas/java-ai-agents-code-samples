package com.varshadas.bedrock.tool;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Deliberately badly designed booking tool for the "silent retry loop" demo.
 *
 * <p>It mimics a legacy backend: the booking code must match {@code UB-YYYYMMDD-CITY}, but neither the
 * tool description nor the parameter says so, and a bad code fails with a bare "400 Bad Request".
 * The model can only guess, so it retries with different formats. Each failure also waits 500 ms
 * to stand in for a slow backend, which makes the retries easy to see in Jaeger.
 *
 * <p>Compare with {@link HardenedReservationTool}. Do not improve this class; it is the "before" picture.
 */
@Component
public class NaiveReservationTool {

    static final Pattern BOOKING_CODE = Pattern.compile("^UB-\\d{8}-[A-Z]{3}$");

    private final BookingRepository bookingRepository;

    public NaiveReservationTool(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Tool(description = "Create a new unicorn booking")
    public String naiveCreateBooking(
            @ToolParam(description = "Booking code") String bookingCode,
            @ToolParam(description = "Rider name") String riderName) throws InterruptedException {
        if (bookingCode == null || !BOOKING_CODE.matcher(bookingCode).matches()) {
            Thread.sleep(500); // simulated slow legacy backend
            throw new IllegalArgumentException("400 Bad Request: Invalid bookingCode");
        }
        bookingRepository.save(new UnicornBooking(bookingCode, riderName,
                LocalDate.parse(bookingCode.substring(3, 11), DateTimeFormatter.BASIC_ISO_DATE)));
        return "CONFIRMED: " + bookingCode + " for " + riderName;
    }
}
