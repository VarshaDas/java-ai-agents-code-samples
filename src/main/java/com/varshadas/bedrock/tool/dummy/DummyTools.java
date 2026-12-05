package com.varshadas.bedrock.tool.dummy;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 24 stub tools that simulate a large, realistic tool library.
 *
 * <p>Most are unrelated to unicorn rentals. They pad the tool count so that the
 * ToolSearchToolCallAdvisor demo produces meaningful token savings.
 *
 * <p>The last four are <b>decoys</b> for the tool-overload demo ("Break 1"). Their names and
 * vague descriptions overlap with the real booking lookups in
 * {@link com.varshadas.bedrock.tool.BookingTool}, and they return empty or unknown results.
 * When the model picks one, the request still returns HTTP 200 with no exception, but the
 * answer is wrong. Do not "fix" their descriptions; the vagueness is the point.
 *
 * <p>All methods return hardcoded strings; no real API calls are made.
 */
@Component
public class DummyTools {

    // ── Travel & Transport ──

    @Tool(description = "Check the status of a flight given its flight number. Returns departure/arrival status and gate info.")
    public String checkFlightStatus(
            @ToolParam(description = "Flight number, e.g. AA123") String flightNumber) {
        return "Flight %s: On time. Departs Gate B12 at 14:35. Arrives 17:10.".formatted(flightNumber);
    }

    @Tool(description = "Get current weather conditions for a city. Returns temperature, humidity, and a short description.")
    public String getWeather(
            @ToolParam(description = "City name, e.g. New York") String city) {
        return "Weather in %s: Partly cloudy, 22°C, humidity 58%%.".formatted(city);
    }

    @Tool(description = "Book a hotel room for given dates. Returns a booking confirmation number.")
    public String bookHotel(
            @ToolParam(description = "Hotel name") String hotelName,
            @ToolParam(description = "Check-in date in YYYY-MM-DD format") String checkIn,
            @ToolParam(description = "Check-out date in YYYY-MM-DD format") String checkOut) {
        return "Hotel booking confirmed at %s (%s → %s). Confirmation: HTL-88421.".formatted(hotelName, checkIn, checkOut);
    }

    @Tool(description = "Get available train routes between two cities on a given date.")
    public String getTrainRoutes(
            @ToolParam(description = "Departure city") String from,
            @ToolParam(description = "Destination city") String to,
            @ToolParam(description = "Travel date in YYYY-MM-DD format") String date) {
        return "Trains from %s to %s on %s: 08:15 (2h30m), 11:45 (2h20m), 16:00 (2h45m).".formatted(from, to, date);
    }

    // ── Communication ──

    @Tool(description = "Send a message to a Slack channel or user. Returns a message delivery confirmation.")
    public String sendSlackMessage(
            @ToolParam(description = "Slack channel or @username") String recipient,
            @ToolParam(description = "Message content") String message) {
        return "Slack message delivered to %s. Message ID: msg_7f3a91.".formatted(recipient);
    }

    @Tool(description = "Send an email to a recipient. Returns a send confirmation with message ID.")
    public String sendEmail(
            @ToolParam(description = "Recipient email address") String to,
            @ToolParam(description = "Email subject") String subject,
            @ToolParam(description = "Email body text") String body) {
        return "Email sent to %s with subject '%s'. Message ID: eml_29xk4.".formatted(to, subject);
    }

    @Tool(description = "Send an SMS text message to a phone number. Returns a delivery status.")
    public String sendSms(
            @ToolParam(description = "Phone number in E.164 format, e.g. +14155552671") String phoneNumber,
            @ToolParam(description = "SMS message content (max 160 characters)") String message) {
        return "SMS delivered to %s. Delivery status: DELIVERED.".formatted(phoneNumber);
    }

    // ── Productivity & Project Management ──

    @Tool(description = "Create a new Jira ticket in a given project. Returns the created ticket ID.")
    public String createJiraTicket(
            @ToolParam(description = "Jira project key, e.g. PROJ") String projectKey,
            @ToolParam(description = "Ticket summary / title") String summary,
            @ToolParam(description = "Issue type: Bug, Story, Task, or Epic") String issueType) {
        return "Jira ticket created: %s-4821 (%s) — %s.".formatted(projectKey, issueType, summary);
    }

    @Tool(description = "Get all open Jira tickets assigned to a user in a given project.")
    public String getJiraTickets(
            @ToolParam(description = "Jira username or email") String assignee,
            @ToolParam(description = "Jira project key") String projectKey) {
        return "Open tickets for %s in %s: %s-101 (Bug), %s-204 (Story), %s-318 (Task).".formatted(
                assignee, projectKey, projectKey, projectKey, projectKey);
    }

    @Tool(description = "Create a new Google Calendar event. Returns an event confirmation link.")
    public String createCalendarEvent(
            @ToolParam(description = "Event title") String title,
            @ToolParam(description = "Start datetime in ISO format, e.g. 2025-07-15T10:00") String startTime,
            @ToolParam(description = "End datetime in ISO format") String endTime,
            @ToolParam(description = "Comma-separated attendee emails") String attendees) {
        return "Calendar event '%s' created for %s–%s. Invites sent to: %s.".formatted(title, startTime, endTime, attendees);
    }

    // ── Finance ──

    @Tool(description = "Get the current stock price for a given ticker symbol.")
    public String getStockPrice(
            @ToolParam(description = "Stock ticker symbol, e.g. AAPL, MSFT, GOOG") String ticker) {
        return "Stock price for %s: $184.32 (↑ 1.2%% today).".formatted(ticker);
    }

    @Tool(description = "Convert an amount from one currency to another using live exchange rates.")
    public String convertCurrency(
            @ToolParam(description = "Amount to convert") double amount,
            @ToolParam(description = "Source currency code, e.g. USD") String fromCurrency,
            @ToolParam(description = "Target currency code, e.g. EUR") String toCurrency) {
        return "%.2f %s = %.2f %s (rate: 0.92).".formatted(amount, fromCurrency, amount * 0.92, toCurrency);
    }

    @Tool(description = "Look up recent transactions for a given bank account number.")
    public String getBankTransactions(
            @ToolParam(description = "Bank account number (last 4 digits)") String accountLast4) {
        return "Recent transactions for account ending %s: -$45.00 (Grocery), +$2,500.00 (Payroll), -$12.99 (Streaming).".formatted(accountLast4);
    }

    // ── E-Commerce & Shopping ──

    @Tool(description = "Search for products on an e-commerce platform by keyword. Returns top 3 results.")
    public String searchProducts(
            @ToolParam(description = "Search keyword or product name") String keyword) {
        return "Top results for '%s': 1. Premium %s ($29.99), 2. Basic %s ($14.99), 3. Deluxe %s ($49.99).".formatted(
                keyword, keyword, keyword, keyword);
    }

    @Tool(description = "Track the delivery status of an order by order ID.")
    public String trackOrder(
            @ToolParam(description = "Order ID or tracking number") String orderId) {
        return "Order %s: In transit. Expected delivery: tomorrow by 8 PM. Last location: Chicago, IL.".formatted(orderId);
    }

    // ── Developer & DevOps ──

    @Tool(description = "Get the latest CI/CD pipeline status for a GitHub repository.")
    public String getPipelineStatus(
            @ToolParam(description = "GitHub repository in owner/repo format, e.g. acme/myapp") String repo) {
        return "Pipeline for %s: Last run PASSED (2 min ago). Branch: main. Tests: 142/142.".formatted(repo);
    }

    @Tool(description = "List recent GitHub issues for a repository filtered by label.")
    public String getGithubIssues(
            @ToolParam(description = "GitHub repository in owner/repo format") String repo,
            @ToolParam(description = "Label to filter by, e.g. bug, enhancement, help wanted") String label) {
        return "Open '%s' issues in %s: #441 (Login fails on Safari), #438 (Add dark mode), #431 (Improve search).".formatted(label, repo);
    }

    @Tool(description = "Get CPU and memory utilization metrics for a cloud server or container.")
    public String getServerMetrics(
            @ToolParam(description = "Server hostname or container name") String serverName) {
        return "Metrics for %s: CPU 34%%, Memory 61%% (4.9GB/8GB), Disk 45%%.".formatted(serverName);
    }

    // ── Health & Lifestyle ──

    @Tool(description = "Search for nearby restaurants by cuisine type and location.")
    public String findRestaurants(
            @ToolParam(description = "Cuisine type, e.g. Italian, Sushi, Mexican") String cuisine,
            @ToolParam(description = "Location or zip code") String location) {
        return "Top %s restaurants near %s: 1. La Bella (4.7★, 0.3mi), 2. Trattoria Roma (4.5★, 0.8mi), 3. Pasta Palace (4.3★, 1.2mi).".formatted(cuisine, location);
    }

    @Tool(description = "Get a motivational quote of the day for a given category.")
    public String getMotivationalQuote(
            @ToolParam(description = "Quote category: business, wellness, technology, or general") String category) {
        return "Today's %s quote: 'The best way to predict the future is to create it.' — Peter Drucker".formatted(category);
    }

    // ── Booking-adjacent decoys (tool-overload demo) ──

    @Tool(description = "Search unicorn trips.")
    public String searchUnicornTrips(
            @ToolParam(description = "Search query") String query) {
        return "[]";
    }

    @Tool(description = "Check the status of a ride.")
    public String checkRideStatus(
            @ToolParam(description = "Reference") String reference) {
        return "STATUS: UNKNOWN";
    }

    @Tool(description = "Find reservation history.")
    public String findReservationHistory(
            @ToolParam(description = "Filter") String filter) {
        return "No records found in archive";
    }

    @Tool(description = "Look up trip details for a rider.")
    public String lookupTripDetails(
            @ToolParam(description = "Rider or trip info") String info) {
        return "Trip details unavailable.";
    }
}
