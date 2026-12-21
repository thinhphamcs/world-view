package com.worldviewfeed.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.worldviewfeed.dto.PageResponse;
import com.worldviewfeed.dto.Story;
import com.worldviewfeed.entity.RssEntry;
import com.worldviewfeed.repository.RssEntryRepository;

@Service 
public class NewsService {
    private final RssEntryRepository rssEntryRepository;
    public NewsService(RssEntryRepository rssEntryRepository) {
        this.rssEntryRepository = rssEntryRepository;
    }

    public PageResponse<Story> getNews(int page, int limit) {
        Page<RssEntry> result = rssEntryRepository.findAllByOrderByPublishedAtDescIdDesc(PageRequest.of(page, limit));
        Page<Story> stories = result.map(Story::from);
        return PageResponse.from(stories);
    }
}
