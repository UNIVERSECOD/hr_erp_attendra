package com.hic.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "employee_directory_search")
public class EmployeeDirectoryEntry {
    @Id private Long id;
    @Column(name = "tenant_id") private Long tenantId;
    @Column(name = "vehicle_plates", columnDefinition = "text") private String vehiclePlates;
    @Column(name = "search_text", columnDefinition = "text") private String searchText;
}
