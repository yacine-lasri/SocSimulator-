package soc.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import soc.dao.Repository;
import soc.exception.EntityNotFoundException;
import soc.model.Alert;
import soc.model.Analyst;
import soc.model.Incident;
import soc.model.IncidentStatus;
import soc.model.Severity;

public class IncidentService {
    private final Repository<Incident> incidents;
    private long lastId;

    public IncidentService(Repository<Incident> incidents) {
        this.incidents = Objects.requireNonNull(incidents);
        lastId = incidents.findAll().stream().mapToLong(Incident::getId).max().orElse(0);
    }

    public synchronized Incident open(String title, Severity severity) {
        return saveNew(new Incident.Builder().title(title).severity(severity));
    }

    public synchronized Incident openFromAlert(Alert alert) {
        String ip = alert.getEvent().getSourceIp();
        for (Incident incident : incidents.findAll()) {
            boolean active = incident.getStatus() != IncidentStatus.RESOLVED;
            if (active && incident.getAlerts().stream()
                    .anyMatch(previous -> ip.equals(previous.getEvent().getSourceIp()))) {
                Severity severity = incident.getSeverity();
                if (alert.getSeverity().compareTo(severity) > 0) severity = alert.getSeverity();
                Incident updated = incident.toBuilder().severity(severity).addAlert(alert).build();
                incidents.update(updated);
                return updated;
            }
        }
        String title = alert.getRuleName() + " depuis " + ip;
        return saveNew(new Incident.Builder().title(title).severity(alert.getSeverity()).addAlert(alert));
    }

    private Incident saveNew(Incident.Builder builder) {
        Incident incident = builder.id(lastId + 1).build();
        incidents.add(incident);
        lastId = incident.getId();
        return incident;
    }

    public List<Incident> findAll() {
        return incidents.findAll();
    }

    public synchronized void delete(long id) {
        incidents.delete(id);
    }

    private Incident find(long id) {
        return incidents.findById(id).orElseThrow(
                () -> new EntityNotFoundException("Incident introuvable : #" + id));
    }

    public synchronized Incident assign(long id, Analyst analyst) {
        Incident incident = find(id);
        if (incident.getStatus() == IncidentStatus.RESOLVED) {
            throw new IllegalStateException("Cet incident est deja resolu.");
        }
        Incident updated = incident.toBuilder().analyst(Objects.requireNonNull(analyst))
                .status(IncidentStatus.IN_PROGRESS).build();
        incidents.update(updated);
        return updated;
    }

    public synchronized Incident resolve(long id, String reason) {
        Incident incident = find(id);
        if (incident.getStatus() != IncidentStatus.IN_PROGRESS) {
            throw new IllegalStateException("Seul un incident en cours peut etre resolu.");
        }
        Incident updated = incident.toBuilder().status(IncidentStatus.RESOLVED)
                .closedAt(LocalDateTime.now()).resolutionNote(reason).build();
        incidents.update(updated);
        return updated;
    }
}
