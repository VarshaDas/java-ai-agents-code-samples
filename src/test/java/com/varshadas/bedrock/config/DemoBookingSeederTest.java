package com.varshadas.bedrock.config;

import com.varshadas.bedrock.model.UnicornBooking;
import com.varshadas.bedrock.repository.BookingRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The seeded booking must exist exactly once, on the Friday that "this Friday" resolves to. */
class DemoBookingSeederTest {

    private final BookingRepository repository = mock(BookingRepository.class);
    private final DemoBookingSeeder seeder = new DemoBookingSeeder(repository);
    private final LocalDate friday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.FRIDAY));

    @Test
    void seedsOneConfirmedBookingForVarshaOnTheUpcomingFriday() {
        when(repository.save(any(UnicornBooking.class))).thenAnswer(call -> call.getArgument(0));

        seeder.run(null);

        var saved = ArgumentCaptor.forClass(UnicornBooking.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getCustomerName()).isEqualTo("Varsha");
        assertThat(saved.getValue().getPackageName()).isEqualTo("RAINBOW");
        assertThat(saved.getValue().getBookingDate()).isEqualTo(friday);
        assertThat(saved.getValue().getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void doesNotSeedTwice() {
        when(repository.existsByCustomerNameIgnoreCaseAndBookingDate("Varsha", friday)).thenReturn(true);

        seeder.run(null);

        verify(repository, never()).save(any());
    }
}
