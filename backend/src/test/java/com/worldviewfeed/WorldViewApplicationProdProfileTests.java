package com.worldviewfeed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.worldviewfeed.service.DirectRssEntryPublisher;
import com.worldviewfeed.service.RssEntryPublisher;

@SpringBootTest
@ActiveProfiles({"prod", "test"})
public class WorldViewApplicationProdProfileTests {
    @Autowired
    private ApplicationContext context;

    @Test
    public void publisher_prodProfile_isDirectPublisher() {
        // Arrange + Act
        RssEntryPublisher publisher = context.getBean(RssEntryPublisher.class);
        // Assert
        assertInstanceOf(DirectRssEntryPublisher.class, publisher);
    }

    @Test
    public void kafkaTemplate_prodProfile_notCreated() {
        // Arrange + Act
        Map<String, KafkaTemplate> templates = context.getBeansOfType(KafkaTemplate.class);
        // Assert
        assertTrue(templates.isEmpty());
    }

    @Test
    public void kafkaAdmin_prodProfile_notCreated() {
        // Arrange + Act
        Map<String, KafkaAdmin> admins = context.getBeansOfType(KafkaAdmin.class);
        // Assert
        assertTrue(admins.isEmpty());
    }

    @Test
    public void corsOrigins_prodProfile_isProdDomain() {
        // Arrange + Act
        String env = context.getEnvironment().getProperty("world-view.cors.allowed-origins");
        // Assert
        assertEquals("https://worldviewfeed.com", env);
    }

    @Test
    public void sqlLog_prodProfile_isInfo() {
        // Arrange + Act
        String log = context.getEnvironment().getProperty("logging.level.org.hibernate.SQL");
        // Assert
        assertEquals("info", log);
    }
}
