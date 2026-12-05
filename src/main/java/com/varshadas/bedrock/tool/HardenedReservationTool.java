package com.varshadas.bedrock.tool;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Hardened booking tool for the "silent retry loop" demo: the same legacy rule as
 * {@link NaiveReservationTool}, made usable by the model.
 *
 * <p>The fix has two parts in this class:
 * <ul>
 *   <li><b>Explicit contract</b>: a typed {@link BookingRequest} whose {@code @ToolParam} spells out the
 *       booking-code format with an example, so the model gets it right on the first call.</li>
 *   <li><b>Actionable error</b>: if the code is still wrong, the error says what was received, what is
 *       expected, gives an example and asks for one retry, so the model can correct itself.</li>
 * </ul>
 * The third part, a cap on calls per tool, lives in the tool-calling configuration.
 */
@Component
public class HardenedReservationTool {

    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.BASIC_ISO_DATE; // yyyyMMdd

    private final BookingRepository bookingRepository;

    public HardenedReservationTool(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    /** Typed tool input. The descriptions are sent to the model as the JSON schema. */
    public record BookingRequest(
            @ToolParam(description = "Booking code in strict format UB-YYYYMMDD-CITYCODE, e.g., UB-20261205-BLR")
            String bookingCode,
            @ToolParam(description = "Full name of the rider")
            String riderName
    ) {}

    @Tool(description = """
            Create a new unicorn booking. Build the booking code from the ride date and the
            3-letter city code as UB-YYYYMMDD-CITYCODE, e.g. a ride in BLR on Dec 5, 2026 is UB-20261205-BLR.""")
    public String hardenedCreateBooking(BookingRequest request) {
        String code = request.bookingCode();
        LocalDate rideDate = code != null && NaiveReservationTool.BOOKING_CODE.matcher(code).matches()
                ? parseDate(code.substring(3, 11)) : null;
        if (rideDate == null) {
            throw new IllegalArgumentException("Invalid bookingCode '" + code
                    + "'. Expected format: UB-YYYYMMDD-CITYCODE (Example: UB-20261205-BLR). Please fix and retry once.");
        }
        bookingRepository.save(new UnicornBooking(code, request.riderName(), rideDate));
        return "CONFIRMED: " + code + " for " + request.riderName();
    }

    private static LocalDate parseDate(String yyyymmdd) {
        try {
            return LocalDate.parse(yyyymmdd, CODE_DATE);
        } catch (DateTimeParseException e) {
            return null; // e.g. UB-20261340-BLR matches the pattern but is not a real date
        }
    }
}
