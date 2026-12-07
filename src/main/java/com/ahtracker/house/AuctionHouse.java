package com.ahtracker.house;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** JPA entity for the {@code auction_house} table (Flyway migration V4). */
@Entity
@Table(name = "auction_house")
public class AuctionHouse {

    @Id // Blizzard's id, e.g. 113
    private Integer id;

    @Column(nullable = false)
    private String name;

    protected AuctionHouse() {
        // JPA needs a no-arg constructor
    }

    public AuctionHouse(int id, String name) {
        this.id = id;
        this.name = name;
    }

    public Integer getId() { return id; }
    public String getName() { return name; }
}
