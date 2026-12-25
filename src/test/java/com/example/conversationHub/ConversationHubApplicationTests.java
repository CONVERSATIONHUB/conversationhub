package com.example.conversationHub;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:conversationhub-context;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@org.springframework.test.context.ActiveProfiles("test")
class ConversationHubApplicationTests {

	@Test
	void contextLoads() {
	}

}
