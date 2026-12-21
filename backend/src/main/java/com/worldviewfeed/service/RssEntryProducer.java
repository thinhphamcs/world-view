package com.worldviewfeed.service;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.worldviewfeed.constant.KafkaTopics;
import com.worldviewfeed.dto.RssEntryDto;

@Service
public class RssEntryProducer {
    private final KafkaTemplate<String, RssEntryDto> kafkaTemplate;
    
    public RssEntryProducer(KafkaTemplate<String, RssEntryDto> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void send(RssEntryDto rssEntryDto) {
        kafkaTemplate.send(KafkaTopics.RSS_ENTRIES, rssEntryDto.link(), rssEntryDto);
    }
}