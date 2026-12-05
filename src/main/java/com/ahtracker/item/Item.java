package com.ahtracker.item;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** JPA entity for the {@code item} table (Flyway migration V2). */
@Entity
@Table(name = "item")
public class Item {

    @Id // Blizzard's id, so we assign it ourselves (no @GeneratedValue)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String quality;

    @Column(name = "vendor_sell_price", nullable = false)
    private long vendorSellPrice;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected Item() {
        // JPA needs a no-arg constructor
    }

    public Item(long id, String name, String quality, long vendorSellPrice, Instant fetchedAt) {
        this.id = id;
        this.name = name;
        this.quality = quality;
        this.vendorSellPrice = vendorSellPrice;
        this.fetchedAt = fetchedAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getQuality() { return quality; }
    public long getVendorSellPrice() { return vendorSellPrice; }
    public Instant getFetchedAt() { return fetchedAt; }
}
