package edu.uiu.aoop.traffic.jobs;

import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Worker-pool execution for heavy work (what-if compare, 24h sweep,
 * calibration, prediction, Green Light optimisation).
 *
 * <p>Threading design (viva summary): the simulation engine has one loop
 * thread; WebSocket sending has one broadcaster thread; everything expensive
 * and parallelisable runs here on a bounded pool of named daemon threads
 * ({@code sim-worker-N}). There is deliberately <em>not</em> one thread per
 * vehicle: vehicles are plain objects updated by the single engine thread,
 * which keeps the simulation deterministic and avoids lock contention.
 *
 * <p>Jobs support progress reporting and cooperative cancellation: tasks
 * should poll {@link JobContext#isCancelled()} between units of work.
 */
@Service
public class SimulationJobService {

    private static final Logger log = LoggerFactory.getLogger(SimulationJobService.class);
    private static final int MAX_RETAINED_JOBS = 100;

    public enum JobStatus {
        QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
    }

    /** Passed to tasks so they can report progress and observe cancellation. */
    public static final class JobContext {
        private final AtomicInteger progressPercent = new AtomicInteger(0);
        private volatile boolean cancelled = false;

        public void setProgress(int percent) {
            progressPercent.set(Math.max(0, Math.min(100, percent)));
        }

        public int getProgress() {
            return progressPercent.get();
        }

        public boolean isCancelled() {
            return cancelled || Thread.currentThread().isInterrupted();
        }

        void markCancelled() {
            cancelled = true;
        }
    }

    private static final class Job {
        private final String id;
        private final String name;
        private final JobContext context = new JobContext();
        private final Instant createdAt = Instant.now();
        private volatile JobStatus status = JobStatus.QUEUED;
        private volatile Object result;
        private volatile String error;
        private volatile Future<?> future;
        private volatile Instant finishedAt;

        private Job(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** JSON view of a job returned by the job API. */
    public record JobView(
            String id,
            String name,
            JobStatus status,
            int progressPercent,
            Object result,
            String error,
            Instant createdAt,
            Instant finishedAt) {
    }

    private final ExecutorService pool;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    public SimulationJobService(@Value("${app.jobs.worker-threads:4}") int workerThreads) {
        int threads = Math.max(1, Math.min(16, workerThreads));
        AtomicInteger sequence = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "sim-worker-" + sequence.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        this.pool = Executors.newFixedThreadPool(threads, factory);
        log.info("Simulation worker pool started with {} thread(s)", threads);
    }

    /** The shared pool, e.g. for parallel candidate evaluation inside one job. */
    public ExecutorService executor() {
        return pool;
    }

    /** Submits a job and returns its id immediately. */
    public String submit(String name, Function<JobContext, ?> task) {
        pruneFinishedJobs();
        Job job = new Job(UUID.randomUUID().toString(), name);
        jobs.put(job.id, job);
        job.future = pool.submit(() -> runJob(job, task));
        return job.id;
    }

    private void runJob(Job job, Function<JobContext, ?> task) {
        job.status = JobStatus.RUNNING;
        try {
            Object result = task.apply(job.context);
            if (job.context.isCancelled()) {
                job.status = JobStatus.CANCELLED;
            } else {
                job.result = result;
                job.context.setProgress(100);
                job.status = JobStatus.COMPLETED;
            }
        } catch (Exception e) {
            if (job.context.isCancelled()) {
                job.status = JobStatus.CANCELLED;
            } else {
                log.error("Job {} ({}) failed", job.id, job.name, e);
                job.error = e.toString();
                job.status = JobStatus.FAILED;
            }
        } finally {
            job.finishedAt = Instant.now();
            Thread.interrupted(); // do not poison the pooled worker thread
        }
    }

    public JobView get(String id) {
        Job job = jobs.get(id);
        return job == null ? null : toView(job);
    }

    /** Requests cancellation; returns false if the job is unknown or already finished. */
    public boolean cancel(String id) {
        Job job = jobs.get(id);
        if (job == null || job.status == JobStatus.COMPLETED
                || job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
            return false;
        }
        job.context.markCancelled();
        Future<?> future = job.future;
        if (future != null) {
            future.cancel(true);
        }
        if (job.status == JobStatus.QUEUED) {
            job.status = JobStatus.CANCELLED;
            job.finishedAt = Instant.now();
        }
        return true;
    }

    /**
     * Runs a task on the pool and waits with a timeout. Used by the
     * backward-compatible synchronous endpoints so heavy work never runs on
     * an HTTP thread, while the response shape stays unchanged.
     */
    @SuppressWarnings("unchecked")
    public <T> T submitAndWait(String name, Function<JobContext, T> task, long timeoutSeconds) {
        String id = submit(name, task);
        Job job = jobs.get(id);
        try {
            job.future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            cancel(id);
            throw new IllegalStateException(
                    "Timed out after " + timeoutSeconds + "s running " + name + "; job " + id + " cancelled");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            cancel(id);
            throw new IllegalStateException("Interrupted while running " + name, e);
        } catch (Exception e) {
            // runJob captures task failures; fall through to status check.
            log.debug("Job {} future completed exceptionally (captured in job state)", id, e);
        }
        if (job.status == JobStatus.FAILED) {
            throw new IllegalStateException(name + " failed: " + job.error);
        }
        if (job.status == JobStatus.CANCELLED) {
            throw new IllegalStateException(name + " was cancelled");
        }
        return (T) job.result;
    }

    private JobView toView(Job job) {
        return new JobView(
                job.id,
                job.name,
                job.status,
                job.status == JobStatus.COMPLETED ? 100 : job.context.getProgress(),
                job.result,
                job.error,
                job.createdAt,
                job.finishedAt);
    }

    private void pruneFinishedJobs() {
        if (jobs.size() <= MAX_RETAINED_JOBS) {
            return;
        }
        jobs.values().stream()
                .filter(job -> job.finishedAt != null)
                .sorted((a, b) -> a.finishedAt.compareTo(b.finishedAt))
                .limit(Math.max(1, jobs.size() - MAX_RETAINED_JOBS))
                .forEach(job -> jobs.remove(job.id));
    }

    @PreDestroy
    public void shutdown() {
        pool.shutdownNow();
    }
}
