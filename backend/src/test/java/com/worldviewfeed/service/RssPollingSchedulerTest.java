package com.worldviewfeed.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import com. rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.io.FeedException;

import com.worldviewfeed.dto.RssEntryDto;
import com.worldviewfeed.mapper.RssEntryMapper;

@ExtendWith(MockitoExtension.class)
public class RssPollingSchedulerTest {
    @Mock
    private RssFeedService rssFeedService;
    @Mock 
    private RssEntryMapper rssEntryMapper;
    @Mock
    private RssEntryPublisher rssEntryPublisher;
    @InjectMocks
    private RssPollingScheduler rssPollingScheduler;

    @Test
    public void checkForNewEntries_whenFetchSucceeds_sendsEachEntry() throws IOException, FeedException {
        // Arrange
        SyndEntry entry = Mockito.mock(SyndEntry.class);
        List<SyndEntry> entries = List.of(entry);
        RssEntryDto dto = new RssEntryDto("http://www.test.com", "TEST_1", "This is first test", Instant.now(), "NPR");
        Mockito.when(rssFeedService.fetchLatestEntries()).thenReturn(entries);
        Mockito.when(rssEntryMapper.toDto(entry)).thenReturn(dto);
        // Act
        rssPollingScheduler.checkForNewEntries();
        // Assert
        verify(rssEntryPublisher).publish(dto);
    }
    
    @Test
    public void checkForNewEntries_whenFetchThrows_doesNotPropagateException() throws IOException, FeedException {
        // Arrange
        Mockito.when(rssFeedService.fetchLatestEntries()).thenThrow(new RuntimeException("Simulated fetch failure"));
        // Act + Assert
        assertDoesNotThrow(() -> rssPollingScheduler.checkForNewEntries());
    }

    @Test
    public void checkForNewEntries_whenOneSendFails_sendsRemainingEntries() throws IOException, FeedException {
        // Arrange 
        SyndEntry entryFail = Mockito.mock(SyndEntry.class);
        SyndEntry entrySuccess = Mockito.mock(SyndEntry.class);
        List<SyndEntry> entries = List.of(entryFail, entrySuccess);
        RssEntryDto dtoFail = new RssEntryDto("http://www.fail.com", "TEST_FAILED", "This is failed test", Instant.now(), "NPR");
        RssEntryDto dtoSuccess = new RssEntryDto("http://www.success.com", "TEST_PASSED", "This is passed test", Instant.now(), "NPR");
        Mockito.when(rssFeedService.fetchLatestEntries()).thenReturn(entries);
        Mockito.when(rssEntryMapper.toDto(entryFail)).thenReturn(dtoFail);
        Mockito.when(rssEntryMapper.toDto(entrySuccess)).thenReturn(dtoSuccess);
        doThrow(new RuntimeException()).when(rssEntryPublisher).publish(dtoFail);
        // Act
        rssPollingScheduler.checkForNewEntries();
        // Assert
        verify(rssEntryPublisher).publish(dtoSuccess);
    }

    @Test
    public void checkForNewEntries_missingTitle_skipsEntry() throws IOException, FeedException {
        // Arrange
        SyndEntry entry = Mockito.mock(SyndEntry.class);
        List<SyndEntry> entries = List.of(entry);
        RssEntryDto dto = new RssEntryDto("http://www.test.com", null, "This is missing title", Instant.now(), "NPR");
        Mockito.when(rssFeedService.fetchLatestEntries()).thenReturn(entries);
        Mockito.when(rssEntryMapper.toDto(entry)).thenReturn(dto);
        // Act
        rssPollingScheduler.checkForNewEntries();
        // Assert
        verify(rssEntryPublisher, never()).publish(any());
    }

    @Test
    public void checkForNewEntries_blankSummary_skipsEntry() throws IOException, FeedException {
        // Arrange
        SyndEntry entry = Mockito.mock(SyndEntry.class);
        List<SyndEntry> entries = List.of(entry);
        RssEntryDto dto = new RssEntryDto("http://www.test.com", "TEST_BLANK_SUMMARY", " ", Instant.now(), "NPR");
        Mockito.when(rssFeedService.fetchLatestEntries()).thenReturn(entries);
        Mockito.when(rssEntryMapper.toDto(entry)).thenReturn(dto);
        // Act
        rssPollingScheduler.checkForNewEntries();
        // Assert
        verify(rssEntryPublisher, never()).publish(any());
    }

    @Test
    public void checkForNewEntries_oneIncompleteEntry_sendsRemainingEntries() throws IOException, FeedException {
        // Arrange 
        SyndEntry entryIncomplete = Mockito.mock(SyndEntry.class);
        SyndEntry entrySuccess = Mockito.mock(SyndEntry.class);
        List<SyndEntry> entries = List.of(entryIncomplete, entrySuccess);
        RssEntryDto dtoIncomplete = new RssEntryDto("http://www.fail.com", "MISSING_SUMMARY", null, Instant.now(), "NPR");
        RssEntryDto dtoSuccess = new RssEntryDto("http://www.success.com", "TEST_PASSED", "This is passed test", Instant.now(), "NPR");
        Mockito.when(rssFeedService.fetchLatestEntries()).thenReturn(entries);
        Mockito.when(rssEntryMapper.toDto(entryIncomplete)).thenReturn(dtoIncomplete);
        Mockito.when(rssEntryMapper.toDto(entrySuccess)).thenReturn(dtoSuccess);
        // Act
        rssPollingScheduler.checkForNewEntries();
        // Assert
        verify(rssEntryPublisher).publish(dtoSuccess);
        verify(rssEntryPublisher,never()).publish(dtoIncomplete);
    }
}
