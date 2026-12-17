package com.amnex.uc34.equipment.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CsvTest {

    @Test
    void quotesCommasQuotesAndNewlines() {
        assertEquals("1,\"a,b\",\"say \"\"hi\"\"\",\r\n", new Csv().row(1, "a,b", "say \"hi\"", null).toString());
    }

    @Test
    void neutralisesSpreadsheetFormulas() {
        assertEquals("'=SUM(A1)", Csv.cell("=SUM(A1)"));
        assertEquals("'@cmd", Csv.cell("@cmd"));
        assertEquals("-3.5", Csv.cell(-3.5));
    }
}
