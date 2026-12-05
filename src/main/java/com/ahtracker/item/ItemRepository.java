package com.ahtracker.item;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ItemRepository extends JpaRepository<Item, Long> {

    /** Spring Data turns this name into: WHERE lower(name) LIKE lower('%text%') ORDER BY name LIMIT 20 */
    List<Item> findTop20ByNameContainingIgnoreCaseOrderByNameAsc(String text);

    /**
     * Item ids that appear in the newest snapshot but that we have no name for yet.
     * LEFT JOIN + "IS NULL" is the SQL way of saying "rows on the left with no match on the right".
     */
    @Query(value = """
            SELECT DISTINCT ip.item_id
            FROM item_price ip
            LEFT JOIN item i ON i.id = ip.item_id
            WHERE ip.snapshot_id = (SELECT max(id) FROM snapshot)
              AND i.id IS NULL
            """, nativeQuery = true)
    List<Long> findItemIdsMissingMetadata();
}
