package soc.ui;

import soc.dao.InMemoryRepository;
import soc.model.Analyst;
import soc.model.Incident;
import soc.model.Severity;
import soc.service.IncidentService;
import soc.exception.EntityNotFoundException;
import soc.model.AnalystLevel;
import soc.service.AnalystService;
import java.util.Locale;
import java.util.Scanner;

import soc.rule.BruteForceRule;
import soc.model.Alert;
import soc.model.AuthEvent;
import soc.model.NetworkEvent;
import soc.model.SecurityEvent;
import soc.model.WebEvent;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        showEvents();
        AnalystService analysts = new AnalystService(new InMemoryRepository<>(Analyst::getId));
        IncidentService incidents = new IncidentService(new InMemoryRepository<>(Incident::getId));
        BruteForceRule rule = new BruteForceRule();
        long nextEventId = 4;
        LocalDateTime simulationTime = LocalDateTime.now();
        Scanner input = new Scanner(System.in);
        while (true) {
            System.out.println("1. Ajouter un analyste | 2. Lister les analystes");
            System.out.println("3. Ouvrir un incident | 4. Lister les incidents | 5. Attribuer ou transferer | 6. Resoudre | 7. Simuler cinq echecs de connexion | 8. Supprimer un incident | 0. Quitter");
            if (!input.hasNextLine()) return;
            String choice = input.nextLine().trim();
            switch (choice) {
                case "0" -> { return; }
                case "1" -> {
                    System.out.println("Nom de l'analyste ?");
                    if (!input.hasNextLine()) return;
                    String name = input.nextLine().trim();
                    System.out.println("Niveau (N1 ou N2) ?");
                    if (!input.hasNextLine()) return;
                    String level = input.nextLine().trim().toUpperCase(Locale.ROOT);
                    if (name.isBlank() || !(level.equals("N1") || level.equals("N2"))) {
                        System.out.println("Saisis un nom et un niveau N1 ou N2.");
                        continue;
                    }
                    Analyst analyst = analysts.create(name, AnalystLevel.valueOf(level));
                    System.out.println("Analyste ajoute (#" + analyst.getId() + ").");
                }
                case "2" -> {
                    List<Analyst> entries = analysts.findAll();
                    if (entries.isEmpty()) System.out.println("Aucun analyste.");
                    for (Analyst analyst : entries) {
                        System.out.printf("#%d - %s (%s)%n", analyst.getId(),
                                analyst.getName(), analyst.getLevel());
                    }
                }
                case "3", "4", "5", "6", "8" -> {
                    try {
                        incidentAction(choice, input, incidents, analysts);
                    } catch (NumberFormatException e) {
                        System.out.println("Saisis un identifiant numerique.");
                    } catch (EntityNotFoundException | IllegalStateException | IllegalArgumentException e) {
                        System.out.println(e.getMessage());
                    } catch (java.util.NoSuchElementException e) {
                        return;
                    }
                }
                case "7" -> {
                    // Each scenario starts outside the previous detection window.
                    simulationTime = simulationTime.plusMinutes(2);
                    for (int i = 0; i < 5; i++) {
                        AuthEvent event = new AuthEvent("admin", false, nextEventId++,
                                simulationTime.plusSeconds(i * 7L), "10.0.0.9");
                        System.out.printf("Echec %d/5 a %s - %s%n", i + 1, event.getTimeStamp(), event.describe());
                        rule.evaluate(event).ifPresent(alert -> printIncident(incidents.openFromAlert(alert)));
                    }
                }
                default -> System.out.println("Choix invalide.");
            }
        }
    }

    private static String read(Scanner input, String prompt) {
        System.out.println(prompt);
        return input.nextLine().trim();
    }

    private static void incidentAction(String choice, Scanner input, IncidentService incidents,
            AnalystService analysts) {
        switch (choice) {
            case "3" -> {
                String title = read(input, "Titre de l'incident ?");
                if (title.isBlank()) throw new IllegalArgumentException("Saisis un titre.");
                String level = read(input, "Gravite (LOW, MEDIUM, HIGH, CRITICAL) ?");
                Severity severity;
                try {
                    severity = Severity.valueOf(level.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Gravite inconnue.");
                }
                printIncident(incidents.open(title, severity));
            }
            case "4" -> {
                List<Incident> entries = incidents.findAll();
                if (entries.isEmpty()) System.out.println("Aucun incident.");
                entries.forEach(Main::printIncident);
            }
            case "5" -> {
                long id = Long.parseLong(read(input, "ID de l'incident ?"));
                long analystId = Long.parseLong(read(input, "ID de l'analyste ?"));
                printIncident(incidents.assign(id, analysts.findById(analystId)));
            }
            case "8" -> {
                long id = Long.parseLong(read(input, "ID de l'incident a supprimer ?"));
                incidents.delete(id);
                System.out.println("Incident #" + id + " supprime.");
            }
            case "6" -> {
                long id = Long.parseLong(read(input, "ID de l'incident a resoudre ?"));
                String reason = read(input, "Raison de cloture (verification ou action effectuee) ?");
                printIncident(incidents.resolve(id, reason));
            }
        }
    }

    private static void printIncident(Incident incident) {
        Analyst analyst = incident.getAnalyst();
        String owner = analyst == null ? "Non attribue" : analyst.getName() + " (" + analyst.getLevel() + ")";
        System.out.printf("#%d - %s | %s | %s | %s%n", incident.getId(), incident.getTitle(),
                incident.getSeverity(), incident.getStatus(), owner);
        for (Alert alert : incident.getAlerts()) {
            System.out.printf("Alerte #%d - %s : 5 echecs depuis la meme IP en 60 secondes maximum.%n",
                    alert.getId(), alert.getRuleName());
        }
        if (incident.getResolutionNote() != null) {
            System.out.println("Raison de cloture : " + incident.getResolutionNote());
        }
    }

    private static void showEvents() {
        LocalDateTime now = LocalDateTime.now();

        List<SecurityEvent> events = new ArrayList<>();
        events.add(new NetworkEvent(22, "TCP", 1, now, "192.168.1.5"));
        events.add(new WebEvent("GET", "/login?id=1", "", 2, now, "10.0.0.7"));
        events.add(new AuthEvent("admin", true, 3, now, "10.0.0.9"));

        for (SecurityEvent event : events) {
            System.out.println(event.describe());
        }
    }
}
