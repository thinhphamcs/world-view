package com.worldviewfeed.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.rometools.rome.feed.synd.SyndEntry;

import com.worldviewfeed.dto.RssEntryDto;
import com.worldviewfeed.mapper.RssEntryMapper;

@Service
public class RssPollingScheduler {
    private static final Logger logger = LoggerFactory.getLogger(RssPollingScheduler.class);
    private final RssFeedService rssFeedService;
    private final RssEntryMapper rssEntryMapper;
    private final RssEntryPublisher rssEntryPublisher;

    public RssPollingScheduler(RssFeedService rssFeedService, RssEntryMapper rssEntryMapper, RssEntryPublisher rssEntryPublisher) {
        this.rssFeedService = rssFeedService;
        this.rssEntryMapper = rssEntryMapper;
        this.rssEntryPublisher = rssEntryPublisher;
    }   

    @Scheduled(fixedDelay = 900000)
    public void checkForNewEntries() {
        try {
            List<SyndEntry> newEntries = rssFeedService.fetchLatestEntries();
            logger.info(newEntries.size() + " news entries fetched from the RSS feed.");
            int sentCount = 0;
            int skippedCount = 0;
            for(SyndEntry entry : newEntries) {
                try {
                    RssEntryDto dto = rssEntryMapper.toDto(entry);
                    if(!dto.isComplete()) {
                        logger.warn("Skipping entry {}: missing title or summary", dto.link());
                        skippedCount++;
                    }
                    else {
                        rssEntryPublisher.publish(dto);
                        sentCount++;
                    }
                } catch(Exception e) {
                    logger.error("Failed to publish entry {}", entry.getLink(), e);
                }
            }
            logger.info("Published {} entries, skipped {} incomplete", sentCount, skippedCount);
        } catch (Exception e) {
            logger.error("Error occurred while fetching latest RSS entries.", e);
        }
    }
}
