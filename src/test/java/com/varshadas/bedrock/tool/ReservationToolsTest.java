package com.varshadas.bedrock.tool;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import com.varshadas.bedrock.tool.HardenedReservationTool.BookingRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Locks the retry-loop demo contract: the naive tool fails with a bare "400" and the hardened tool fails
 * with a message the model can act on. Both accept the same valid code.
 */
class ReservationToolsTest {

    private final BookingRepository repository = mock(BookingRepository.class);
    private final NaiveReservationTool naive = new NaiveReservationTool(repository);
    private final HardenedReservationTool hardened = new HardenedReservationTool(repository);

    @Test
    void naiveToolRejectsBadCodeWithBareErrorAndSavesNothing() {
        assertThatThrownBy(() -> naive.naiveCreateBooking("BLR20261205", "Rahul"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("400 Bad Request: Invalid bookingCode");
        verify(repository, never()).save(any());
    }

    @Test
    void naiveToolWaitsAboutHalfASecondOnFailure() {
        long start = System.nanoTime();
        assertThatThrownBy(() -> naive.naiveCreateBooking("nope", "Rahul")).isInstanceOf(IllegalArgumentException.class);
        assertThat((System.nanoTime() - start) / 1_000_000).isGreaterThanOrEqualTo(450);
    }

    @Test
    void naiveToolAcceptsValidCodeAndSavesBookingDate() throws Exception {
        String result = naive.naiveCreateBooking("UB-20261205-BLR", "Rahul");

        assertThat(result).isEqualTo("CONFIRMED: UB-20261205-BLR for Rahul");
        var saved = ArgumentCaptor.forClass(UnicornBooking.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getBookingCode()).isEqualTo("UB-20261205-BLR");
        assertThat(saved.getValue().getBookingDate()).isEqualTo(LocalDate.of(2026, 12, 5));
    }

    @Test
    void hardenedToolConfirmsValidCode() {
        String result = hardened.hardenedCreateBooking(new BookingRequest("UB-20261205-BLR", "Rahul"));

        assertThat(result).isEqualTo("CONFIRMED: UB-20261205-BLR for Rahul");
        verify(repository).save(any(UnicornBooking.class));
    }

    @Test
    void hardenedErrorTellsTheModelWhatWasSentTheFormatAndAnExample() {
        assertThatThrownBy(() -> hardened.hardenedCreateBooking(new BookingRequest("DEC-5-BLR", "Rahul")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid bookingCode 'DEC-5-BLR'")
                .hasMessageContaining("UB-YYYYMMDD-CITYCODE")
                .hasMessageContaining("UB-20261205-BLR")
                .hasMessageContaining("retry once");
        verify(repository, never()).save(any());
    }

    @Test
    void hardenedToolRejectsCodesThatMatchThePatternButAreNotRealDates() {
        assertThatThrownBy(() -> hardened.hardenedCreateBooking(new BookingRequest("UB-20261340-BLR", "Rahul")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid bookingCode 'UB-20261340-BLR'");
    }

    @Test
    void hardenedToolRejectsMissingCode() {
        assertThatThrownBy(() -> hardened.hardenedCreateBooking(new BookingRequest(null, "Rahul")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid bookingCode 'null'");
    }
}
