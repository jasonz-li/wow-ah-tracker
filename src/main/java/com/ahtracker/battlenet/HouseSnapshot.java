package com.ahtracker.battlenet;

import com.ahtracker.snapshot.Listing;

import java.time.Instant;
import java.util.List;

/**
 * One fetch of one WoW: Forever auction house: its commodity listings and its
 * gear listings, merged into one list.
 *
 * @param lastModified when Blizzard regenerated the data (HTTP Last-Modified),
 *                     used so we never store the same hour twice
 */
public record HouseSnapshot(int houseId, String houseName, Instant lastModified, List<Listing> listings) {}
