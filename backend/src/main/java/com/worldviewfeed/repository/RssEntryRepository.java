package com.worldviewfeed.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.worldviewfeed.entity.RssEntry;

public interface RssEntryRepository extends JpaRepository<RssEntry, Long> {
    boolean existsByLink(String link);
    Page<RssEntry> findAllByOrderByPublishedAtDescIdDesc(Pageable pageable);
}
