package com.varshadas.bedrock.repository;

import com.varshadas.bedrock.model.UnicornBooking;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

/** Spring Data repository for {@link UnicornBooking} persistence. */
public interface BookingRepository extends JpaRepository<UnicornBooking, Long> {
    List<UnicornBooking> findByCustomerNameIgnoreCaseOrderByCreatedAtDesc(String customerName);
    List<UnicornBooking> findByBookingDateOrderByIdAsc(LocalDate bookingDate);
    boolean existsByCustomerNameIgnoreCaseAndBookingDate(String customerName, LocalDate bookingDate);
}
