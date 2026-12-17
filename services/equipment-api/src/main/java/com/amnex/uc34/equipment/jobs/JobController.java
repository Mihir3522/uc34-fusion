package com.amnex.uc34.equipment.jobs;

import com.amnex.uc34.equipment.audit.AuditService;
import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/jobs")
@PreAuthorize("hasRole('ADMIN')")
public class JobController {
    private final JobService jobs;
    private final JobRunRepository runs;
    private final AuditService audit;

    public JobController(JobService jobs, JobRunRepository runs, AuditService audit) {
        this.jobs = jobs;
        this.runs = runs;
        this.audit = audit;
    }

    @GetMapping
    public Map<String, Object> list() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("jobs", JobService.JOBS);
        List<JobRun> recent = runs.findAllByOrderByStartedAtDesc(PageRequest.of(0, 30));
        out.put("runs", recent);
        return out;
    }

    @PostMapping("/{name}/run")
    public JobRun run(@PathVariable String name, Principal who) {
        if (!JobService.JOBS.containsKey(name)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown job");
        }
        JobRun r = jobs.run(name, who.getName());
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "the job is already running");
        }
        audit.record(who.getName(), "job.run", "job", name, Map.of("status", r.getStatus()));
        return r;
    }
}
