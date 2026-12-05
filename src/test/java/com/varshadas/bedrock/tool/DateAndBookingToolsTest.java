package com.varshadas.bedrock.tool;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Covers the lookups behind the tool-overload demo: "this Friday" must resolve to a date, and the date lookup
 * must return the seeded booking's details or a clear message.
 */
class DateAndBookingToolsTest {

    private static final Pattern RESOLVED = Pattern.compile("^.+ is (\\d{4}-\\d{2}-\\d{2})$");

    private final DateTimeTool dateTimeTool = new DateTimeTool();
    private final BookingRepository repository = mock(BookingRepository.class);
    private final BookingTool bookingTool = new BookingTool(repository);

    @Test
    void resolvesThisFridayNextFridayAndPlainFridayToTheUpcomingFriday() {
        for (String reference : List.of("Friday", "this Friday", "next friday", "  THIS   friday ")) {
            var matcher = RESOLVED.matcher(dateTimeTool.resolveRelativeDate(reference));
            assertThat(matcher.matches()).as(reference).isTrue();
            LocalDate date = LocalDate.parse(matcher.group(1));
            assertThat(date.getDayOfWeek()).as(reference).isEqualTo(DayOfWeek.FRIDAY);
            assertThat(date).as(reference).isAfter(LocalDate.now());
        }
    }

    @Test
    void resolvesTodayAndTomorrow() {
        assertThat(dateTimeTool.resolveRelativeDate("today")).isEqualTo(LocalDate.now().toString());
        assertThat(dateTimeTool.resolveRelativeDate("this tomorrow")).isEqualTo(LocalDate.now().plusDays(1).toString());
    }

    @Test
    void reportsAnUnresolvableDayInsteadOfThrowing() {
        assertThat(dateTimeTool.resolveRelativeDate("someday")).isEqualTo("Could not resolve 'someday' to a date");
    }

    @Test
    void findBookingsByDateReturnsBookingDetails() {
        var date = LocalDate.of(2026, 12, 4);
        when(repository.findByBookingDateOrderByIdAsc(date))
                .thenReturn(List.of(new UnicornBooking("Varsha", "RAINBOW", date, 3, true)));

        assertThat(bookingTool.findBookingsByDate("2026-12-04"))
                .contains("Bookings on 2026-12-04")
                .contains("Varsha")
                .contains("RAINBOW")
                .contains("status: CONFIRMED");
    }

    @Test
    void findBookingsByDateExplainsEmptyAndInvalidInput() {
        assertThat(bookingTool.findBookingsByDate("2026-12-05")).isEqualTo("No bookings found on 2026-12-05.");
        assertThat(bookingTool.findBookingsByDate("Friday")).contains("Invalid date 'Friday'").contains("YYYY-MM-DD");
    }

    @Test
    void getBookingByIdReportsAMissingBooking() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThat(bookingTool.getBookingById(99L)).isEqualTo("No booking found with ID 99.");
    }
}
