package com.varshadas.bedrock.config;

import com.varshadas.bedrock.tool.BookingTool;
import com.varshadas.bedrock.tool.DateTimeTool;
import com.varshadas.bedrock.tool.LocationTool;
import com.varshadas.bedrock.tool.PricingCalculatorTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects where the agent's Unicorn Rentals tools come from.
 *
 * <p>Two modes, chosen by {@code app.tools.mode}:
 * <ul>
 *   <li>{@code local} (default): the {@code @Tool} classes in this application's {@code tool/}
 *       package are registered directly. No MCP server is needed.</li>
 *   <li>{@code mcp}: tools are discovered from the MCP server on port 8083. The MCP client
 *       auto-configuration supplies the {@link ToolCallbackProvider}, so this class defines nothing.</li>
 * </ul>
 *
 * <p>Run with {@code SPRING_PROFILES_ACTIVE=mcp} to switch. That profile also turns the MCP client on,
 * which must stay off in local mode because the client connects to the server at startup.
 * Only one {@link ToolCallbackProvider} exists in either mode, so the chat configs inject it by type.
 */
@Configuration
public class UnicornToolsConfig {

    @Bean
    @ConditionalOnProperty(name = "app.tools.mode", havingValue = "local", matchIfMissing = true)
    public ToolCallbackProvider localTools(DateTimeTool dateTimeTool,
                                           PricingCalculatorTool pricingCalculatorTool,
                                           BookingTool bookingTool,
                                           LocationTool locationTool) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(dateTimeTool, pricingCalculatorTool, bookingTool, locationTool)
                .build();
    }
}
