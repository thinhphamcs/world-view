package com.worldviewfeed.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.worldviewfeed.constant.KafkaTopics;
import com.worldviewfeed.dto.RssEntryDto;

@ConditionalOnProperty(
    name = "world-view.messaging.mode",
    havingValue = "kafka",
    matchIfMissing = false
)
@Service
public class RssEntryProducer implements RssEntryPublisher {
    private final KafkaTemplate<String, RssEntryDto> kafkaTemplate;
    
    public RssEntryProducer(KafkaTemplate<String, RssEntryDto> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(RssEntryDto rssEntryDto) {
        kafkaTemplate.send(KafkaTopics.RSS_ENTRIES, rssEntryDto.link(), rssEntryDto);
    }
}