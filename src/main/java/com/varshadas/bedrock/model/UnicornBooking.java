package com.varshadas.bedrock.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * JPA entity representing a unicorn rental booking.
 *
 * <p>Created by the {@link com.varshadas.bedrock.tool.BookingTool} when the AI agent
 * confirms a reservation. Stored in the H2 database alongside chat memory.
 */
@Entity
@Table(name = "UNICORN_BOOKINGS")
public class UnicornBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String packageName;

    @Column(nullable = false)
    private LocalDate bookingDate;

    @Column(nullable = false)
    private int duration;

    private boolean includeInsurance;
    @Column(length = 20)
    private String status = "CONFIRMED";
    /** Legacy booking code (UB-YYYYMMDD-CITY), set only by the retry-loop demo tools. */
    @Column(length = 20)
    private String bookingCode;

    @Column(updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public UnicornBooking() {}

    public UnicornBooking(String customerName, String packageName, LocalDate bookingDate, int duration, boolean includeInsurance) {
        this.customerName = customerName;
        this.packageName = packageName;
        this.bookingDate = bookingDate;
        this.duration = duration;
        this.includeInsurance = includeInsurance;
    }

    public UnicornBooking(String bookingCode, String customerName, LocalDate bookingDate) {
        this(customerName, "SPARKLE", bookingDate, 1, false);
        this.bookingCode = bookingCode;
    }
    public Long getId() { return id; }
    public String getCustomerName() { return customerName; }
    public String getPackageName() { return packageName; }
    public LocalDate getBookingDate() { return bookingDate; }
    public int getDuration() { return duration; }
    public boolean isIncludeInsurance() { return includeInsurance; }
    public String getBookingCode() { return bookingCode; }
    public String getStatus() { return status == null ? "CONFIRMED" : status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
