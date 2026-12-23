package com.worldviewfeed;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import com.worldviewfeed.service.DirectRssEntryPublisher;
import com.worldviewfeed.service.RssEntryConsumer;
import com.worldviewfeed.service.RssEntryProducer;
import com.worldviewfeed.service.RssEntryPublisher;

@SpringBootTest(
    properties = "world-view.messaging.mode=direct"
)
@ActiveProfiles("test")
public class WorldViewApplicationDirectModeTests {
    @Autowired
    private ApplicationContext context;

    @Test
    public void publisher_directMode_isDirectPublisher() {
        // Arrange + Act
        RssEntryPublisher publisher = context.getBean(RssEntryPublisher.class);
        // Assert
        assertInstanceOf(DirectRssEntryPublisher.class, publisher);
    }

    @Test
    public void producer_directMode_notCreated() {
        // Arrange + Act
        Map<String, RssEntryProducer> producers = context.getBeansOfType(RssEntryProducer.class);
        // Assert
        assertTrue(producers.isEmpty());
    }

    @Test
    public void consumer_directMode_notCreated() {
        // Arrange + Act
        Map<String, RssEntryConsumer> consumers = context.getBeansOfType(RssEntryConsumer.class);
        // Assert
        assertTrue(consumers.isEmpty());
    }
}
