package com.worldviewfeed.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.worldviewfeed.dto.RssEntryDto;

@ConditionalOnProperty(
    name = "world-view.messaging.mode",
    havingValue = "direct",
    matchIfMissing = true
)
@Service
public class DirectRssEntryPublisher implements RssEntryPublisher {
    private final RssEntryService rssEntryService;
    public DirectRssEntryPublisher(RssEntryService rssEntryService) {
        this.rssEntryService = rssEntryService;
    }

    @Override
    public void publish(RssEntryDto rssEntryDto) {
        rssEntryService.saveIfNew(rssEntryDto);
    }
}
