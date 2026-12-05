package com.varshadas.bedrock.tool;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
/**
 * Tool for creating and retrieving unicorn rental bookings.
 *
 * <p>This is a stateful tool — it persists bookings to the database via {@link BookingRepository},
 * allowing the model to take real actions (not just generate text). The model collects
 * booking details through conversation and calls this tool to finalize the reservation.
 *
 * <p>The lookup descriptions are deliberately specific (what is searched, which input format,
 * what comes back) so the model can tell them apart from look-alike tools such as the decoys
 * in {@code DummyTools}.
 */
@Component
public class BookingTool {
    private final BookingRepository bookingRepository;
    public BookingTool(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }
    @Tool(description = "Book a unicorn rental. Stores the booking in the database and returns a confirmation with booking ID.")
    public String createBooking(
            @ToolParam(description = "Customer name") String customerName,
            @ToolParam(description = "Package: SPARKLE, RAINBOW, MAGICAL_KINGDOM, or CORPORATE") String packageName,
            @ToolParam(description = "Booking date in YYYY-MM-DD format") String bookingDate,
            @ToolParam(description = "Duration in hours (or days for CORPORATE)") int duration,
            @ToolParam(description = "Whether to include optional insurance") boolean includeInsurance) {
        var booking = bookingRepository.save(
                new UnicornBooking(customerName, packageName.toUpperCase(), LocalDate.parse(bookingDate), duration, includeInsurance));
        return "Booking confirmed! ID: %d — %s booked the %s package on %s for %d %s (insurance: %s)".formatted(
                booking.getId(), customerName, packageName, bookingDate, duration,
                packageName.equalsIgnoreCase("CORPORATE") ? "day(s)" : "hour(s)",
                includeInsurance ? "yes" : "no");
    }
    @Tool(description = """
            Get every Unicorn Rentals booking (past and upcoming) made under a customer's name.
            Use this when the user asks for "my bookings" and you know their name but not a date or booking ID.
            Returns booking ID, package, date, duration, insurance and status for each booking.""")
    public String getBookings(@ToolParam(description = "Customer name exactly as booked, e.g. Varsha. Case-insensitive.") String customerName) {
        var bookings = bookingRepository.findByCustomerNameIgnoreCaseOrderByCreatedAtDesc(customerName);
        if (bookings.isEmpty()) return "No bookings found for %s.".formatted(customerName);
        return format("Bookings for %s:".formatted(customerName), bookings);
    }
    @Tool(description = """
            Find Unicorn Rentals bookings scheduled on one specific calendar date.
            Use this to check a user's unicorn trip or rental booking for a given day, e.g. "my booking this Friday".
            Resolve relative days ("this Friday", "tomorrow") to a date first with resolveRelativeDate.
            Returns booking ID, customer, package, duration, insurance and status (CONFIRMED or CANCELLED).""")
    public String findBookingsByDate(
            @ToolParam(description = "Booking date in YYYY-MM-DD format, e.g. 2026-12-04") String bookingDate) {
        LocalDate date;
        try {
            date = LocalDate.parse(bookingDate);
        } catch (DateTimeParseException e) {
            return "Invalid date '%s'. Use YYYY-MM-DD format, e.g. 2026-12-04.".formatted(bookingDate);
        }
        var bookings = bookingRepository.findByBookingDateOrderByIdAsc(date);
        if (bookings.isEmpty()) return "No bookings found on %s.".formatted(date);
        return format("Bookings on %s:".formatted(date), bookings);
    }
    @Tool(description = """
            Get one Unicorn Rentals booking by its numeric booking ID (the ID returned when the booking was created).
            Use this only when the user gives a booking ID or confirmation number.""")
    public String getBookingById(@ToolParam(description = "Numeric booking ID, e.g. 1") long bookingId) {
        return bookingRepository.findById(bookingId)
                .map(b -> format("Booking %d:".formatted(bookingId), List.of(b)))
                .orElse("No booking found with ID %d.".formatted(bookingId));
    }
    private String format(String header, List<UnicornBooking> bookings) {
        var sb = new StringBuilder(header).append('\n');
        for (var b : bookings) {
            sb.append("- ID %d: %s, %s package on %s, %d hrs, insurance: %s, status: %s\n".formatted(
                    b.getId(), b.getCustomerName(), b.getPackageName(), b.getBookingDate(), b.getDuration(),
                    b.isIncludeInsurance() ? "yes" : "no", b.getStatus()));
        }
        return sb.toString();
    }
}
