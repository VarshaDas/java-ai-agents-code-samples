package com.varshadas.bedrock.config;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/**
 * Seeds one known booking at startup so booking lookups in the tool-overload demo have a ground truth.
 *
 * <p>The booking is for rider "Varsha" on the upcoming Friday, computed the same way as
 * {@code DateTimeTool.resolveRelativeDate("Friday")}, so "this Friday" always matches it on demo day.
 * The seed is skipped if that booking already exists (the H2 database is file-based and survives restarts).
 */
@Component
public class DemoBookingSeeder implements ApplicationRunner {

    static final String DEMO_RIDER = "Varsha";

    private static final Logger log = LoggerFactory.getLogger(DemoBookingSeeder.class);

    private final BookingRepository bookingRepository;

    public DemoBookingSeeder(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        LocalDate friday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.FRIDAY));
        if (bookingRepository.existsByCustomerNameIgnoreCaseAndBookingDate(DEMO_RIDER, friday)) {
            log.info("Demo booking already present: {} on {}", DEMO_RIDER, friday);
            return;
        }
        var booking = bookingRepository.save(new UnicornBooking(DEMO_RIDER, "RAINBOW", friday, 3, true));
        log.info("Seeded demo booking ID {}: {} RAINBOW on {} (CONFIRMED)", booking.getId(), DEMO_RIDER, friday);
    }
}
