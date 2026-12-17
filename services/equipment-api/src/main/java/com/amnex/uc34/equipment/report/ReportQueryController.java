package com.amnex.uc34.equipment.report;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.config.SecurityConfig;
import com.amnex.uc34.equipment.report.ReportCatalogue.ReportDef;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Reports page: the catalogue, a report run on screen, and the same run as a CSV download. */
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize(SecurityConfig.ANY_ROLE)
public class ReportQueryController {
    private static final Set<String> SEVERITIES = Set.of("MINOR", "MAJOR", "CRITICAL");
    private static final Set<String> STATUSES = Set.of("OPEN", "ACKNOWLEDGED", "RESOLVED");
    private static final int MAX_DAYS = 92;

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final RuntimeSettings settings;

    public ReportQueryController(JdbcTemplate jdbc, AuditService audit, RuntimeSettings settings) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.settings = settings;
    }

    /** Reports this user may run. */
    @GetMapping("/catalogue")
    public List<Map<String, Object>> catalogue(Authentication who) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ReportDef d : ReportCatalogue.REPORTS.values()) {
            if (allowed(d, who)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", d.id());
                m.put("title", d.title());
                m.put("description", d.description());
                m.put("columns", d.columns());
                m.put("filters", d.filters());
                out.add(m);
            }
        }
        return out;
    }

    @GetMapping("/run/{id}")
    public Map<String, Object> run(@PathVariable String id,
                                   @RequestParam(required = false) String from,
                                   @RequestParam(required = false) String to,
                                   @RequestParam(required = false) String asset,
                                   @RequestParam(required = false) String severity,
                                   @RequestParam(required = false) String status,
                                   Authentication who) {
        ReportDef d = find(id, who);
        Instant[] period = period(from, to);
        List<List<Object>> rows = query(d, period, asset, severity, status);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", d.id());
        out.put("title", d.title());
        out.put("columns", d.columns());
        out.put("rows", rows);
        out.put("from", period[0].toString());
        out.put("to", period[1].toString());
        out.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        return out;
    }

    @GetMapping("/run/{id}/csv")
    public ResponseEntity<String> csv(@PathVariable String id,
                                      @RequestParam(required = false) String from,
                                      @RequestParam(required = false) String to,
                                      @RequestParam(required = false) String asset,
                                      @RequestParam(required = false) String severity,
                                      @RequestParam(required = false) String status,
                                      Authentication who) {
        ReportDef d = find(id, who);
        if (!settings.flag("flag.exports")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "exports are switched off");
        }
        Instant[] period = period(from, to);
        Csv csv = new Csv().row(d.columns().toArray());
        for (List<Object> row : query(d, period, asset, severity, status)) {
            csv.row(row.toArray());
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("from", period[0].toString());
        details.put("to", period[1].toString());
        if (asset != null && !asset.isBlank()) {
            details.put("asset", asset);
        }
        audit.record(who.getName(), "report.export", "report", d.id() + ".csv", details);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + d.id() + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString());
    }

    private List<List<Object>> query(ReportDef d, Instant[] period, String asset, String severity, String status) {
        String a = blankToNull(asset);
        String sev = blankToNull(severity);
        String st = blankToNull(status);
        if (a != null && !a.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid asset");
        }
        if (sev != null && !SEVERITIES.contains(sev)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid severity");
        }
        if (st != null && !STATUSES.contains(st)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid status");
        }
        Object[] args = new Object[d.params().size()];
        for (int i = 0; i < args.length; i++) {
            args[i] = switch (d.params().get(i)) {
                case "from" -> Timestamp.from(period[0]);
                case "to" -> Timestamp.from(period[1]);
                case "asset" -> a;
                case "severity" -> sev;
                case "status" -> st;
                default -> throw new IllegalStateException("unknown report parameter");
            };
        }
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(d.sql(), args)) {
            List<Object> row = new ArrayList<>(d.columns().size());
            for (String c : d.columns()) {
                row.add(plain(r.get(c)));
            }
            rows.add(row);
        }
        return rows;
    }

    private static ReportDef find(String id, Authentication who) {
        ReportDef d = ReportCatalogue.REPORTS.get(id);
        if (d == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "no such report");
        }
        if (!allowed(d, who)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "this report needs an extra permission");
        }
        return d;
    }

    private static boolean allowed(ReportDef d, Authentication who) {
        if (d.permission() == null) {
            return true;
        }
        String needed = "P_" + d.permission();
        return who.getAuthorities().stream().anyMatch(g -> needed.equals(g.getAuthority()));
    }

    /** Dates are whole days in UTC, the end day inclusive. Default: the last 7 days. */
    private static Instant[] period(String from, String to) {
        try {
            Instant end = blankToNull(to) == null ? Instant.now()
                    : LocalDate.parse(to.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant start = blankToNull(from) == null ? end.minus(7, ChronoUnit.DAYS)
                    : LocalDate.parse(from.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
            if (!start.isBefore(end)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "the start date must be before the end date");
            }
            if (ChronoUnit.DAYS.between(start, end) > MAX_DAYS) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "choose a period of at most 92 days");
            }
            return new Instant[] {start, end};
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dates must look like 2026-12-17");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Numbers and booleans stay as they are; times become ISO text; everything else is text. */
    private static Object plain(Object v) {
        if (v == null || v instanceof Number || v instanceof Boolean) {
            return v;
        }
        if (v instanceof Timestamp t) {
            return t.toInstant().truncatedTo(ChronoUnit.SECONDS).toString();
        }
        return String.valueOf(v);
    }
}
