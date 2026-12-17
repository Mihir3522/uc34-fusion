package com.amnex.uc34.equipment.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amnex.uc34.equipment.report.ReportCatalogue.ReportDef;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReportCatalogueTest {

    @Test
    void everyReportBindsExactlyTheParametersItsSqlExpects() {
        assertTrue(ReportCatalogue.REPORTS.size() >= 7);
        for (ReportDef d : ReportCatalogue.REPORTS.values()) {
            long placeholders = d.sql().chars().filter(c -> c == '?').count();
            assertEquals(placeholders, d.params().size());
            assertTrue(Set.of("from", "to", "asset", "severity", "status").containsAll(d.params()));
            assertFalse(d.columns().isEmpty());
        }
    }

    @Test
    void reportsAreReadOnlyQueries() {
        for (ReportDef d : ReportCatalogue.REPORTS.values()) {
            String sql = d.sql().toUpperCase();
            assertTrue(sql.startsWith("SELECT "));
            for (String word : new String[] {"INSERT ", "UPDATE ", "DELETE ", "DROP ", ";"}) {
                assertFalse(sql.contains(word));
            }
        }
    }

    @Test
    void auditReportNeedsTheAuditPermission() {
        assertEquals("AUDIT_VIEW", ReportCatalogue.REPORTS.get("user-activity").permission());
    }
}
