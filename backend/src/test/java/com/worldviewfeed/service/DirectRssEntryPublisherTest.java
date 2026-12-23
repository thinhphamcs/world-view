package com.worldviewfeed.service;

import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.worldviewfeed.dto.RssEntryDto;

@ExtendWith(MockitoExtension.class)
public class DirectRssEntryPublisherTest {
    @Mock
    private RssEntryService rssEntryService;
    @InjectMocks
    private DirectRssEntryPublisher directRssEntryPublisher;
    
    @Test
    public void publish_entry_callsSaveIfNew() {
        // Arrange
        RssEntryDto rssEntryDto = new RssEntryDto("http://test.com", "TEST_1", "This is first test", Instant.now(), "Mock up source");
        // Act
        directRssEntryPublisher.publish(rssEntryDto);
        // Assert
        verify(rssEntryService).saveIfNew(rssEntryDto);
    }
}
