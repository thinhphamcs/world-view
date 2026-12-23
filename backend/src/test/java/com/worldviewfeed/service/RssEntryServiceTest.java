package com.worldviewfeed.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.worldviewfeed.dto.RssEntryDto;
import com.worldviewfeed.entity.RssEntry;
import com.worldviewfeed.repository.RssEntryRepository;

@ExtendWith(MockitoExtension.class)
public class RssEntryServiceTest {
    @Mock
    private RssEntryRepository rssEntryRepository;
    @InjectMocks 
    private RssEntryService rssEntryService;

    @Test 
    public void saveIfNew_newLink_savesEntry() {
        // Arrange
        RssEntryDto rssEntryDto = new RssEntryDto("http://test.com", "TEST_1", "This is first test", Instant.now(), "Mock up source");
        // Simulate that the link does not exist in the repository
        when(rssEntryRepository.existsByLink(rssEntryDto.link())).thenReturn(false);
        // Act
        rssEntryService.saveIfNew(rssEntryDto);
        // Assert
        verify(rssEntryRepository).save(any(RssEntry.class));
    }
    
    @Test
    public void saveIfNew_existingLink_skipsSave() {
        // Arrange
        RssEntryDto rssEntryDto = new RssEntryDto("http://test.com", "TEST_2", "This is second test", Instant.now(), "Mock up source");
        // Simulate that the link already exists in the repository
        when(rssEntryRepository.existsByLink(rssEntryDto.link())).thenReturn(true);
        // Act
        rssEntryService.saveIfNew(rssEntryDto);
        // Assert
        verify(rssEntryRepository, never()).save(any(RssEntry.class));
    }

    @Test 
    public void saveIfNew_newLink_savesAllFields() {
        // Arrange
        Instant nowInstant = Instant.now();
        RssEntryDto rssEntryDto = new RssEntryDto("http://test.com", "TEST_3", "This is third test", nowInstant, "Mock up source");
        // Simulate that the link does not exist in the repository
        when(rssEntryRepository.existsByLink(rssEntryDto.link())).thenReturn(false);
        ArgumentCaptor<RssEntry> captor = ArgumentCaptor.forClass(RssEntry.class);
        // Act
        rssEntryService.saveIfNew(rssEntryDto);
        // Assert
        verify(rssEntryRepository).save(captor.capture());
        RssEntry savedEntry = captor.getValue();
        assertEquals("http://test.com", savedEntry.getLink());
        assertEquals("TEST_3", savedEntry.getTitle());
        assertEquals("This is third test", savedEntry.getSummary());
        assertEquals(nowInstant, savedEntry.getPublishedAt());
        assertEquals("Mock up source", savedEntry.getSourceName());
    }

    @Test
    public void saveIfNew_incompleteEntry_skipsSave() {
        // Arrange
        RssEntryDto rssEntryDto = new RssEntryDto("http://test.com", null, "This is fourth test", Instant.now(), "Mock up source");
        // Act
        rssEntryService.saveIfNew(rssEntryDto);
        // Assert
        verify(rssEntryRepository, never()).save(any(RssEntry.class));
        verify(rssEntryRepository, never()).existsByLink(any());
    }
}
