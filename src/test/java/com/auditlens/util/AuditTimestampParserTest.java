package com.auditlens.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AuditTimestampParserTest {
    private final AuditTimestampParser parser = new AuditTimestampParser();

    @ParameterizedTest
    @CsvSource({"1792483200,0", "1792483200.1,100000000", "1792483200.000000001,1",
        "1792483200.123456789,123456789", "1792483200.999999999,999999999", "0.0,0"})
    void preservesDecimalPrecision(String input, int nanos) {
        long seconds = Long.parseLong(input.split("\\.")[0]);
        assertEquals(Instant.ofEpochSecond(seconds, nanos), parser.parse(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1.1", "1.", ".1", "1.1234567890", "NaN", "1e3", " 1.1",
        "9223372036854775808.0", "9223372036854775807.0", "1.2.3"})
    void rejectsInvalidOrOutOfRangeTimestamps(String input) {
        assertThrows(IllegalArgumentException.class, () -> parser.parse(input));
    }
}
