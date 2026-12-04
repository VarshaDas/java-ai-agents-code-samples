package com.varshadas.bedrock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Smoke test: the whole application context starts in the default (local tools, MCP off) mode.
 * Uses an in-memory H2 database so the test never touches the demo data in {@code /tmp/chatmemory}.
 * No AWS credentials are needed because no model call is made.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:contextload;NON_KEYWORDS=TIMESTAMP")
class OpenaiApplicationTests {
	@Test
	void contextLoads() {
	}
}
