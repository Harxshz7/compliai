package com.example.api.reminder;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface ReminderRepository extends TenantScopedRepository<Reminder> {

    List<Reminder> findByTenantIdOrderByRemindOnAscDueDateAsc(UUID tenantId);

    List<Reminder> findByTenantIdAndRemindOnBetweenOrderByRemindOnAscDueDateAsc(
            UUID tenantId, LocalDate from, LocalDate to);

    List<Reminder> findByTenantIdAndSourceTypeAndSourceId(UUID tenantId, String sourceType, UUID sourceId);

    boolean existsByTenantIdAndSourceTypeAndSourceIdAndDueDateAndDaysBefore(
            UUID tenantId, String sourceType, UUID sourceId, LocalDate dueDate, Integer daysBefore);
}
