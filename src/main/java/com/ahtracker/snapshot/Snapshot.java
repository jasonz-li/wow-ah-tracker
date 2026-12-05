package com.ahtracker.snapshot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** JPA entity for the {@code snapshot} table (created by Flyway migration V1). */
@Entity
@Table(name = "snapshot")
public class Snapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // Postgres BIGSERIAL picks the id
    private Long id;

    @Column(name = "last_modified", nullable = false, unique = true)
    private Instant lastModified;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    @Column(name = "listing_count", nullable = false)
    private int listingCount;

    @Column(name = "item_count", nullable = false)
    private int itemCount;

    protected Snapshot() {
        // JPA needs a no-arg constructor
    }

    public Snapshot(Instant lastModified, Instant fetchedAt, int listingCount, int itemCount) {
        this.lastModified = lastModified;
        this.fetchedAt = fetchedAt;
        this.listingCount = listingCount;
        this.itemCount = itemCount;
    }

    public Long getId() { return id; }
    public Instant getLastModified() { return lastModified; }
    public Instant getFetchedAt() { return fetchedAt; }
    public int getListingCount() { return listingCount; }
    public int getItemCount() { return itemCount; }
}
