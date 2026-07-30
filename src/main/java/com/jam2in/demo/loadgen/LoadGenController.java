package com.jam2in.demo.loadgen;

import java.time.Instant;
import java.util.List;

import com.jam2in.demo.loadgen.LoadGenJob.TypeProgress;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clients/{clientId}/loadgen")
public class LoadGenController {

    private final LoadGenService service;

    public LoadGenController(LoadGenService service) {
        this.service = service;
    }

    @PostMapping("/start")
    public ResponseEntity<JobView> start(@PathVariable String clientId,
                                         @ModelAttribute LoadGenRequest request) {
        LoadGenJob job = service.start(clientId, request);
        if (job == null) {
            LoadGenJob existing = service.current(clientId);
            boolean running = existing != null && existing.getStatus() == LoadGenJob.Status.RUNNING;
            String reason = running ? "a job is already running" : "client not found: " + clientId;
            HttpStatus code = running ? HttpStatus.CONFLICT : HttpStatus.NOT_FOUND;
            return ResponseEntity.status(code).body(JobView.error(reason));
        }
        return ResponseEntity.ok(JobView.of(job));
    }

    @GetMapping("/status")
    public JobView status(@PathVariable String clientId) {
        LoadGenJob job = service.current(clientId);
        return job == null ? JobView.none() : JobView.of(job);
    }

    @PostMapping("/cancel")
    public JobView cancel(@PathVariable String clientId) {
        service.cancel(clientId);
        LoadGenJob job = service.current(clientId);
        return job == null ? JobView.none() : JobView.of(job);
    }

    /** JSON snapshot returned to the polling UI. */
    public record JobView(String status, String jobId, String message,
                          Instant startedAt, Instant finishedAt,
                          long durationSeconds, long cycle, Instant deadline,
                          List<TypeView> types) {

        static JobView none() {
            return new JobView("NONE", null, null, null, null, 0, 0, null, List.of());
        }

        static JobView error(String message) {
            return new JobView("ERROR", null, message, null, null, 0, 0, null, List.of());
        }

        static JobView of(LoadGenJob job) {
            List<TypeView> views = job.getTypes().stream().map(TypeView::of).toList();
            return new JobView(job.getStatus().name(), job.getJobId(), job.getMessage(),
                    job.getStartedAt(), job.getFinishedAt(),
                    job.getDurationSeconds(), job.getCycle(), job.getDeadline(), views);
        }
    }

    public record TypeView(String type, long targetKeys, long doneKeys,
                           long targetElements, long doneElements, long errors) {
        static TypeView of(TypeProgress p) {
            return new TypeView(p.getType(), p.getTargetKeys(), p.getDoneKeys().get(),
                    p.getTargetElements(), p.getDoneElements().get(), p.getErrors().get());
        }
    }
}
