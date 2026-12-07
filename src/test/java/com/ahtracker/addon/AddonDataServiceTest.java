package com.ahtracker.addon;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AddonDataServiceTest {

    @Test
    void luaStringEscapesCharactersThatWouldBreakTheFile() {
        assertThat(AddonDataService.luaString("Horde Auction House")).isEqualTo("\"Horde Auction House\"");
        // a quote inside the name must not end the Lua string early
        assertThat(AddonDataService.luaString("say \"hi\"")).isEqualTo("\"say \\\"hi\\\"\"");
        // a backslash must stay a backslash, not start an escape sequence
        assertThat(AddonDataService.luaString("a\\b")).isEqualTo("\"a\\\\b\"");
        // a line break would be a syntax error inside a "..." string
        assertThat(AddonDataService.luaString("line1\nline2")).isEqualTo("\"line1\\nline2\"");
    }
}
