package com.worldviewfeed.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import com.worldviewfeed.constant.KafkaTopics;
import com.worldviewfeed.dto.RssEntryDto;

@ConditionalOnProperty(
    name = "world-view.messaging.mode",
    havingValue = "kafka",
    matchIfMissing = false
)
@Service
public class RssEntryConsumer {
    private final RssEntryService rssEntryService;

    public RssEntryConsumer(RssEntryService rssEntryService) {
        this.rssEntryService = rssEntryService;
    }

    @KafkaListener(topics = KafkaTopics.RSS_ENTRIES)
    public void consume(RssEntryDto rssEntryDto) {
        rssEntryService.saveIfNew(rssEntryDto);
    }
}
    