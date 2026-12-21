package com.worldviewfeed.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import com.worldviewfeed.constant.KafkaTopics;
import com.worldviewfeed.dto.RssEntryDto;
import com.worldviewfeed.repository.RssEntryRepository;
import com.worldviewfeed.entity.RssEntry;

@Service
public class RssEntryConsumer {
    private final RssEntryRepository rssEntryRepository;
    private static final Logger logger = LoggerFactory.getLogger(RssEntryConsumer.class);

    public RssEntryConsumer(RssEntryRepository rssEntryRepository) {
        this.rssEntryRepository = rssEntryRepository;
    }

    @KafkaListener(topics = KafkaTopics.RSS_ENTRIES)
    public void consume(RssEntryDto rssEntryDto) {
        if(!rssEntryDto.isComplete()) {
            logger.warn("Entry {} is incomplete: missing title or summary", rssEntryDto.link());
        }
        else {
            if (rssEntryRepository.existsByLink(rssEntryDto.link())) {
                logger.info("Entry with link {} already exists.", rssEntryDto.link());
            } else {
                // Process the new RSS entry
                RssEntry rssEntry = new RssEntry(
                    rssEntryDto.link(),
                    rssEntryDto.title(),
                    rssEntryDto.summary(),
                    rssEntryDto.publishedAt(),
                    rssEntryDto.sourceName()
                );
                logger.info("Processing new entry with link {}.", rssEntryDto.link());
                rssEntryRepository.save(rssEntry);
            }
        }
    }
}
    