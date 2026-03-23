package com.varshadas.bedrock.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class PricingCalculatorTool {

    private static final int SECURITY_DEPOSIT = 500;
    private static final int INSURANCE_FEE = 50;

    // Prices from the Unicorn Rentals Service Guide
    private static final Map<String, PackageInfo> PACKAGES = Map.of(
            "SPARKLE", new PackageInfo("Sparkle", 150, "hour", 20, "One standard unicorn, basic grooming"),
            "RAINBOW", new PackageInfo("Rainbow", 300, "hour", 50, "One premium unicorn with rainbow mane, handler, glitter trail"),
            "MAGICAL_KINGDOM", new PackageInfo("Magical Kingdom", 500, "hour", 100, "Two unicorns, two handlers, full magical effects"),
            "CORPORATE", new PackageInfo("Corporate", 1000, "day", 100, "Three unicorns, event coordinator, custom branding")
    );

    record PackageInfo(String name, int price, String unit, int maxGuests, String includes) {}

    @Tool(description = "List all available unicorn rental packages with pricing, guest limits, and what's included.")
    public String listPackages() {
        var sb = new StringBuilder("Available Unicorn Rental Packages:\n\n");
        PACKAGES.forEach((key, pkg) -> sb.append("- %s PACKAGE: $%d/%s (up to %d guests) — %s\n".formatted(
                pkg.name().toUpperCase(), pkg.price(), pkg.unit(), pkg.maxGuests(), pkg.includes())));
        sb.append("\nAdditional fees: $%d security deposit (required), $%d insurance (optional)".formatted(SECURITY_DEPOSIT, INSURANCE_FEE));
        return sb.toString();
    }

    @Tool(description = "Calculate the total cost for a unicorn rental. Returns rental cost, deposit, and total with breakdown.")
    public String calculatePrice(
            @ToolParam(description = "Package name: SPARKLE, RAINBOW, MAGICAL_KINGDOM, or CORPORATE") String packageName,
            @ToolParam(description = "Number of hours (or days for CORPORATE package)") int duration,
            @ToolParam(description = "Whether to include optional insurance ($50)") boolean includeInsurance) {

        var pkg = PACKAGES.get(packageName.toUpperCase().replace(" ", "_"));
        if (pkg == null) return "Unknown package: %s. Available: SPARKLE, RAINBOW, MAGICAL_KINGDOM, CORPORATE".formatted(packageName);

        int rentalCost = pkg.price() * duration;
        int deposit = rentalCost / 2; // 50% deposit at booking
        int insurance = includeInsurance ? INSURANCE_FEE : 0;
        int totalDueNow = deposit + SECURITY_DEPOSIT + insurance;
        int totalDueLater = rentalCost - deposit;

        return """
                Pricing Breakdown — %s Package (%d %s%s):
                  Rental cost:      $%d (%d × $%d/%s)
                  Security deposit:  $%d (refundable)
                  Insurance:         $%d%s
                
                  Due at booking (50%%): $%d (rental deposit $%d + security $%d%s)
                  Due 24hrs before:     $%d (remaining rental balance)
                  Total:                $%d""".formatted(
                pkg.name(), duration, pkg.unit(), duration > 1 ? "s" : "",
                rentalCost, duration, pkg.price(), pkg.unit(),
                SECURITY_DEPOSIT,
                insurance, includeInsurance ? "" : " (not selected)",
                totalDueNow, deposit, SECURITY_DEPOSIT, includeInsurance ? " + insurance $%d".formatted(insurance) : "",
                totalDueLater,
                rentalCost + SECURITY_DEPOSIT + insurance);
    }
}
