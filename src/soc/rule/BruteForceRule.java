package soc.rule;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import soc.model.Alert;
import soc.model.AuthEvent;
import soc.model.SecurityEvent;
import soc.model.Severity;

/** Processes the simulator's chronological stream of authentication events. */
public final class BruteForceRule implements DetectionRule {
    private static final int THRESHOLD = 5;
    private static final int WINDOW_SECONDS = 60;
    private final Map<String, Deque<LocalDateTime>> failures = new HashMap<>();
    private long lastAlertId;
    private boolean enabled = true;

    public String getName() { return "BruteForceRule"; }
    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) failures.clear();
    }

    public Optional<Alert> evaluate(SecurityEvent event) {
        if (!enabled || !(event instanceof AuthEvent auth) || auth.isSuccess()) {
            return Optional.empty();
        }
        LocalDateTime now = auth.getTimeStamp();
        LocalDateTime cutoff = now.minusSeconds(WINDOW_SECONDS);
        failures.entrySet().removeIf(entry -> entry.getValue().peekLast().isBefore(cutoff));
        Deque<LocalDateTime> times = failures.computeIfAbsent(auth.getSourceIp(), ip -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst().isBefore(cutoff)) {
            times.removeFirst();
        }
        boolean crossedThreshold = times.size() == THRESHOLD - 1;
        times.addLast(now);
        if (times.size() > THRESHOLD) times.removeFirst();
        if (!crossedThreshold) return Optional.empty();
        return Optional.of(new Alert(++lastAlertId, getName(), Severity.HIGH, auth, now));
    }
}
