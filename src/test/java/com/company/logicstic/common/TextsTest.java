package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class TextsTest {
    @Test
    void maskShowsAtMostTheLastFourCharacters() {
        assertEquals("****6789", Texts.mask("123456789"));
        assertEquals("****2345", Texts.mask("12345"));
        assertEquals("****", Texts.mask("1234"));
        assertNull(Texts.mask(" "));
        assertNull(Texts.mask(null));
    }

    @Test
    void blankToNullTrimsAndDropsBlankText() {
        assertEquals("a b", Texts.blankToNull(" a b "));
        assertNull(Texts.blankToNull(" \t"));
        assertNull(Texts.blankToNull(null));
    }
}
