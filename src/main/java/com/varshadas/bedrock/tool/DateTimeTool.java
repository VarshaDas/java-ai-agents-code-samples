package com.varshadas.bedrock.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Tool for date and time operations.
 *
 * <p>Gives the model the ability to work with dates and times — something LLMs
 * cannot do reliably on their own. Supports current time lookup, deadline calculations,
 * and natural-language day resolution (e.g. "this Saturday").
 */
@Component
public class DateTimeTool {

    @Tool(description = "Get the current date and time in a given timezone. Defaults to UTC if no timezone is provided.")
    public String getCurrentDateTime(@ToolParam(description = "Timezone ID, e.g. America/New_York, Asia/Kolkata. Defaults to UTC.") String timezone) {
        ZoneId zone = (timezone == null || timezone.isBlank()) ? ZoneId.of("UTC") : ZoneId.of(timezone);
        LocalDateTime now = LocalDateTime.now(zone);
        return "Current date/time in %s: %s (%s)".formatted(
                zone, now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy h:mm a")), zone);
    }

    @Tool(description = "Calculate the number of hours between now and a future date/time. Useful for checking cancellation policy deadlines.")
    public String hoursUntil(@ToolParam(description = "Future date-time in ISO format, e.g. 2025-07-20T14:00") String futureDateTime) {
        LocalDateTime future = LocalDateTime.parse(futureDateTime);
        long hours = ChronoUnit.HOURS.between(LocalDateTime.now(), future);
        return "%d hours from now (cancellation policy: full refund if 48+ hrs, 50%% refund if 24-48 hrs, no refund under 24 hrs)".formatted(hours);
    }

    @Tool(description = """
            Convert a relative day such as "this Friday", "next Saturday" or "tomorrow" into a calendar date (YYYY-MM-DD).
            Call this first whenever a booking, trip or rental question mentions a weekday or relative day,
            then pass the date to the booking lookup.""")
    public String resolveRelativeDate(@ToolParam(description = "Day reference to resolve, e.g. Friday, this Friday, next Saturday, tomorrow, today") String dayReference) {
        LocalDate today = LocalDate.now();
        // "this Friday", "next Friday" and "Friday" all resolve to the upcoming Friday
        String day = dayReference.trim().replaceFirst("(?i)^(this|next|coming)\\s+", "");
        if (day.equalsIgnoreCase("today")) return today.toString();
        if (day.equalsIgnoreCase("tomorrow")) return today.plusDays(1).toString();

        try {
            var targetDay = java.time.DayOfWeek.valueOf(day.toUpperCase());
            LocalDate next = today.with(java.time.temporal.TemporalAdjusters.next(targetDay));
            return "%s is %s".formatted(dayReference, next);
        } catch (IllegalArgumentException e) {
            return "Could not resolve '%s' to a date".formatted(dayReference);
        }
    }
}
