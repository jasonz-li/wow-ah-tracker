package com.ahtracker.api;

import com.ahtracker.export.ExportedPrice;
import com.ahtracker.export.PriceExportResponse;
import com.ahtracker.export.PriceExportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks your PriceExportController. Run: .\mvnw.cmd test -Dtest=PriceExportControllerTest */
@WebMvcTest(PriceExportController.class)
class PriceExportControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean PriceExportService priceExportService;

    @Test
    void exportReturnsEveryItemAsJson() throws Exception {
        when(priceExportService.exportLatest(113)).thenReturn(new PriceExportResponse(113,
                Instant.parse("2026-12-05T18:14:59Z"), 2, List.of(
                        new ExportedPrice(2592, 600, 590, 271_678, 620L),
                        new ExportedPrice(6889, 60_000, 60_000, 166_450, null))));

        mockMvc.perform(get("/prices/export").param("house", "113"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionHouseId").value(113))
                .andExpect(jsonPath("$.snapshotTime").value("2026-12-05T18:14:59Z"))
                .andExpect(jsonPath("$.itemCount").value(2))
                .andExpect(jsonPath("$.items[0].id").value(2592))
                .andExpect(jsonPath("$.items[0].market").value(600))
                .andExpect(jsonPath("$.items[0].usual7d").value(620))
                .andExpect(jsonPath("$.items[1].usual7d").doesNotExist());
    }

    @Test
    void noSnapshotYetGives404() throws Exception {
        when(priceExportService.exportLatest(113))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "No price snapshot stored yet"));

        mockMvc.perform(get("/prices/export").param("house", "113"))
                .andExpect(status().isNotFound());
    }
}
