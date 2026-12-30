package com.hic.repository;

import com.hic.model.Employee;
import com.hic.model.Employee.EmploymentStatus;
import com.hic.model.EmployeeArea;
import com.hic.model.EmployeeDirectoryEntry;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.stereotype.Repository;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Locale;

@Repository
@RequiredArgsConstructor
public class EmployeeDirectoryRepository {
    private final EntityManager entityManager;

    public record Filter(Long tenantId, Long branchId, Long departmentId, Long positionId,
                         EmploymentStatus status, String shiftType, String term) {}
    public record Result(Page<Employee> page, long active, long onLeave) {}

    public Result search(Filter filter, Pageable pageable) {
        var cb = entityManager.getCriteriaBuilder();
        var countsQuery = cb.createTupleQuery();
        var counted = countsQuery.from(Employee.class);
        var status = counted.<EmploymentStatus>get("employmentStatus");
        countsQuery.multiselect(status, cb.count(counted))
                .where(matches(cb, countsQuery, counted, filter)).groupBy(status);
        var counts = new EnumMap<EmploymentStatus, Long>(EmploymentStatus.class);
        entityManager.createQuery(countsQuery).getResultList().forEach(row ->
                counts.put(row.get(0, EmploymentStatus.class), row.get(1, Long.class)));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();

        var rows = cb.createQuery(Employee.class);
        var employee = rows.from(Employee.class);
        rows.select(employee).where(matches(cb, rows, employee, filter))
                .orderBy(QueryUtils.toOrders(pageable.getSort(), employee, cb));
        var content = entityManager.createQuery(rows).setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize()).getResultList();
        return new Result(new PageImpl<>(content, pageable, total),
                counts.getOrDefault(EmploymentStatus.ACTIVE, 0L), counts.getOrDefault(EmploymentStatus.ON_LEAVE, 0L));
    }

    private Predicate[] matches(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Employee> employee, Filter filter) {
        var conditions = new ArrayList<Predicate>();
        conditions.add(cb.equal(employee.get("tenantId"), filter.tenantId()));
        conditions.add(filter.status() == null
                ? cb.notEqual(employee.get("employmentStatus"), EmploymentStatus.TERMINATED)
                : cb.equal(employee.get("employmentStatus"), filter.status()));
        if (filter.departmentId() != null) conditions.add(cb.equal(employee.get("departmentId"), filter.departmentId()));
        if (filter.positionId() != null) conditions.add(cb.equal(employee.get("positionId"), filter.positionId()));
        if (filter.branchId() != null) {
            var areas = query.subquery(Long.class);
            var area = areas.from(EmployeeArea.class);
            areas.select(area.get("employeeId")).where(cb.equal(area.get("tenantId"), filter.tenantId()),
                    cb.equal(area.get("employeeId"), employee.get("id")), cb.equal(area.get("branchId"), filter.branchId()));
            conditions.add(cb.or(cb.equal(employee.get("branchId"), filter.branchId()), cb.exists(areas)));
        }
        if (filter.shiftType() != null && !filter.shiftType().isBlank()) {
            var shift = cb.upper(employee.get("shiftType"));
            String value = filter.shiftType().trim().toUpperCase(Locale.ROOT);
            conditions.add(switch (value) {
                case "STANDARD" -> shift.in("MORNING", "NIGHT", "STANDARD");
                case "FLEXIBLE" -> shift.in("FLEXIBLE", "FIRST_ENTRY", "SERBEST", "FREE_SHIFT", "FREE");
                default -> cb.equal(shift, value);
            });
        }
        if (filter.term() != null && !filter.term().isBlank()) {
            String term = filter.term().strip().replace('İ', 'i').replace('I', 'i').replace('ı', 'i').toLowerCase(Locale.ROOT);
            var entries = query.subquery(Long.class);
            var entry = entries.from(EmployeeDirectoryEntry.class);
            var match = cb.gt(cb.locate(entry.get("searchText"), term), 0);
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getAuthorities().stream()
                    .anyMatch(role -> "ROLE_HEAD_OFFICE_HR".equals(role.getAuthority()))) {
                String plate = term.replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
                if (!plate.isEmpty()) match = cb.or(match, cb.gt(cb.locate(entry.get("vehiclePlates"), plate), 0));
            }
            entries.select(entry.get("id")).where(cb.equal(entry.get("tenantId"), filter.tenantId()),
                    cb.equal(entry.get("id"), employee.get("id")), match);
            conditions.add(cb.exists(entries));
        }
        return conditions.toArray(Predicate[]::new);
    }
}
