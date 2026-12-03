package com.railcab.franchise.domain.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationCsvParser.Row;

/** Reading the import file: the header, quoting, line numbers and the caps. */
class LocationCsvParserTest {

    @Test
    void rowsAreReadByColumnNameInAnyOrderWithNumbersAndLines() {
        List<Row> rows = LocationCsvParser.parse("﻿Name, Code ,type,Country_Code,parent-type,parentCode,ACTIVE\r\n"
                + "Andhra,AP,STATE,IN,,,true\r\n\r\n"
                + "\"Vizag, the city\",VZG,CITY,IN,STATE,AP,\n");

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).isEqualTo(new Row(1, 2, "IN", "STATE", "AP", "Andhra", "", "", "true"));
        assertThat(rows.get(1)).isEqualTo(new Row(2, 4, "IN", "CITY", "VZG", "Vizag, the city", "STATE", "AP", ""));
    }

    @Test
    void optionalColumnsMayBeMissingAndShortRowsAreFilledWithBlanks() {
        List<Row> rows = LocationCsvParser.parse("country_code,type,code,name\nIN,STATE,AP\n");

        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r.name()).isEmpty();
            assertThat(r.parentType()).isEmpty();
            assertThat(r.active()).isEmpty();
        });
    }

    @Test
    void quotedValuesMayHoldQuotesAndLineBreaks() {
        List<Row> rows = LocationCsvParser.parse("country_code,type,code,name\nIN,CITY,X,\"The \"\"Big\"\"\ncity\"\nIN,CITY,Y,Plain");

        assertThat(rows.get(0).name()).isEqualTo("The \"Big\"\ncity");
        assertThat(rows.get(1).line()).isEqualTo(4);
    }

    @Test
    void aBrokenFileIsRefusedWithAMessage() {
        assertThatThrownBy(() -> LocationCsvParser.parse(null)).isInstanceOf(FranchiseException.class).hasMessageContaining("empty");
        assertThatThrownBy(() -> LocationCsvParser.parse("  ")).hasMessageContaining("empty");
        assertThatThrownBy(() -> LocationCsvParser.parse("\n\n,,\n")).hasMessageContaining("no header");
        assertThatThrownBy(() -> LocationCsvParser.parse("type,code,name\nTOWN,A,B")).hasMessageContaining("missing the column countrycode");
        assertThatThrownBy(() -> LocationCsvParser.parse("country_code,type,code,name,colour\n")).hasMessageContaining("Unknown column 'colour'");
        assertThatThrownBy(() -> LocationCsvParser.parse("country_code,type,code,name,Code\n")).hasMessageContaining("appears twice");
        assertThatThrownBy(() -> LocationCsvParser.parse("country_code,type,code,name\nIN,CITY,A,\"open")).hasMessageContaining("not closed");
    }

    @Test
    void theFileSizeAndRowCountAreCapped() {
        assertThatThrownBy(() -> LocationCsvParser.parse("x".repeat(LocationConstants.IMPORT_MAX_CSV_CHARS + 1))).hasMessageContaining("too big");
        StringBuilder many = new StringBuilder("country_code,type,code,name\n");
        for (int i = 0; i <= LocationConstants.IMPORT_MAX_ROWS; i++) {
            many.append("IN,CITY,C").append(i).append(",N\n");
        }
        assertThatThrownBy(() -> LocationCsvParser.parse(many.toString())).hasMessageContaining("Too many rows");
        many.setLength(0);
        many.append("country_code,type,code,name\n");
        for (int i = 0; i < LocationConstants.IMPORT_MAX_ROWS; i++) {
            many.append("IN,CITY,C").append(i).append(",N\n");
        }
        assertThat(LocationCsvParser.parse(many.toString())).hasSize(LocationConstants.IMPORT_MAX_ROWS);
    }
}
