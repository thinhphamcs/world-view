package com.worldviewfeed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import com.worldviewfeed.service.RssEntryConsumer;
import com.worldviewfeed.service.RssEntryProducer;
import com.worldviewfeed.service.RssEntryPublisher;

@SpringBootTest
@ActiveProfiles(
	"test"
)
class WorldViewApplicationTests {

	@Autowired
	private ApplicationContext context;
	
	@Test
	public void contextLoads() {}

	@Test
	public void publisher_kafkaMode_isProducer() {
		// Arrange + Act
		RssEntryPublisher publisher = context.getBean(RssEntryPublisher.class);
		// Assert
		assertInstanceOf(RssEntryProducer.class, publisher);
	}

	@Test
	public void consumer_kafkaMode_exists() {
		// Arrange + Act
		Map<String, RssEntryConsumer> consumers = context.getBeansOfType(RssEntryConsumer.class);
		// Assert
		assertEquals(1, consumers.size());
	}

	@Test
	public void flyway_startup_noPendingMigrations() {
		// Arrange + Act
		Flyway flyway = context.getBean(Flyway.class);
		// Assert
		assertEquals(0, flyway.info().pending().length);
	}
}
