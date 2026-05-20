package com.varshadas.bedrock.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Random;

/**
 * Tool for location-based unicorn availability lookups.
 *
 * <p>Used when a user picks a location on the map. The model calls this tool
 * to check which unicorn packages are available near the selected coordinates.
 */
@Component
public class LocationTool {

    private static final Map<String, String[]> ZONE_PACKAGES = Map.of(
            "urban", new String[]{"SPARKLE (1hr)", "RAINBOW (2hr)", "CORPORATE (full day)"},
            "suburban", new String[]{"SPARKLE (1hr)", "RAINBOW (2hr)", "MAGICAL_KINGDOM (4hr)"},
            "rural", new String[]{"MAGICAL_KINGDOM (4hr)", "RAINBOW (2hr)"}
    );

    @Tool(description = """
            Check unicorn rental availability for a given location.
            Call this when the user selects a pickup or drop-off location on the map.
            Returns available packages and estimated arrival time for that area.""")
    public String checkAvailability(
            @ToolParam(description = "Latitude of the selected location") double latitude,
            @ToolParam(description = "Longitude of the selected location") double longitude,
            @ToolParam(description = "Human-readable location name, e.g. 'Downtown Seattle'") String locationName) {

        String zone = classifyZone(latitude, longitude);
        String[] packages = ZONE_PACKAGES.get(zone);
        int etaMinutes = new Random().nextInt(10, 35);

        return """
                Location: %s (%.4f, %.4f)
                Zone: %s
                Available packages: %s
                Estimated unicorn arrival: %d minutes
                Nearest stable: %.1f km away
                """.formatted(locationName, latitude, longitude, zone,
                String.join(", ", packages), etaMinutes,
                etaMinutes * 0.4);
    }

    private String classifyZone(double lat, double lng) {
        // Simple heuristic: use absolute lat to simulate zone classification
        double absLat = Math.abs(lat);
        if (absLat > 45) return "rural";
        if (absLat > 30) return "suburban";
        return "urban";
    }
}
