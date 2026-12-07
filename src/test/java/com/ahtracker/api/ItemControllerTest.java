package com.ahtracker.api;

import com.ahtracker.api.dto.ItemSummary;
import com.ahtracker.item.ItemQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the HTTP layer only: URLs, parameters, JSON shape, status codes.
 * @WebMvcTest starts just the web part of Spring (no database, no schedulers),
 * and MockMvc sends fake HTTP requests without opening a real port.
 * The service is replaced by a Mockito mock.
 */
@WebMvcTest(ItemController.class)
class ItemControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean ItemQueryService itemQueryService;

    @Test
    void searchReturnsMatchingItemsAsJson() throws Exception {
        when(itemQueryService.search("cloth")).thenReturn(List.of(
                new ItemSummary(2592, "Wool Cloth", "COMMON"),
                new ItemSummary(193922, "Wildercloth", "UNCOMMON")));

        mockMvc.perform(get("/items/search").param("name", "cloth"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Wool Cloth"))
                .andExpect(jsonPath("$[1].id").value(193922));
    }

    @Test
    void unknownItemGives404WithAProblemDetail() throws Exception {
        when(itemQueryService.current(999L, 113)).thenThrow(new ItemNotFoundException(999L));

        mockMvc.perform(get("/items/999/current").param("house", "113"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("No price data for item 999"));
    }

    @Test
    void historyRejectsMoreThan90Days() throws Exception {
        mockMvc.perform(get("/items/2592/history").param("house", "113").param("days", "500"))
                .andExpect(status().isBadRequest());

        // Bad input is stopped at the door: the service is never even called
        verifyNoInteractions(itemQueryService);
    }

    @Test
    void searchRejectsATooShortName() throws Exception {
        mockMvc.perform(get("/items/search").param("name", "a"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void historyRejectsANonNumberId() throws Exception {
        mockMvc.perform(get("/items/abc/history").param("house", "113"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pricesNeedAnAuctionHouse() throws Exception {
        // Every auction house has its own prices, so asking without ?house= is an error
        mockMvc.perform(get("/items/2592/current"))
                .andExpect(status().isBadRequest());
    }
}
