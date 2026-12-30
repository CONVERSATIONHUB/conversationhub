package com.example.conversationHub.service;

import com.example.conversationHub.repository.SlotRecurrenceRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class WorkingScheduleMaterializationJob {

    private static final System.Logger LOG = System.getLogger(WorkingScheduleMaterializationJob.class.getName());
    private final SlotRecurrenceRepository recurrenceRepository;
    private final SlotRecurrenceService recurrenceService;

    public WorkingScheduleMaterializationJob(SlotRecurrenceRepository recurrenceRepository,
                                             SlotRecurrenceService recurrenceService) {
        this.recurrenceRepository = recurrenceRepository;
        this.recurrenceService = recurrenceService;
    }

    @Scheduled(fixedDelayString = "${availability.materialization.scan-ms:21600000}",
            initialDelayString = "${availability.materialization.initial-delay-ms:30000}")
    public void materializeUpcomingWorkingSchedules() {
        LocalDate from = LocalDate.now();
        LocalDate through = from.plusMonths(3);
        for (Long providerId : recurrenceRepository.findProviderIdsWithActiveSchedules(from)) {
            try {
                recurrenceService.materializeFutureSlots(providerId, from, through);
            } catch (RuntimeException error) {
                LOG.log(System.Logger.Level.WARNING,
                        "Could not materialize working schedule for provider id " + providerId, error);
            }
        }
    }
}
