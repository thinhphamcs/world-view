package com.worldviewfeed.service;

import com.worldviewfeed.dto.RssEntryDto;

public interface RssEntryPublisher {
    void publish(RssEntryDto rssEntryDto);
}
