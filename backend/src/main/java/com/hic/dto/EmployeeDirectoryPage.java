package com.hic.dto;

import lombok.Getter;
import org.springframework.data.domain.Page;

import java.util.List;

@Getter
public class EmployeeDirectoryPage extends PaginatedResponse<EmployeeResponseDTO> {
    private final long activeCount;
    private final long onLeaveCount;

    public EmployeeDirectoryPage(List<EmployeeResponseDTO> content, Page<?> page, long activeCount, long onLeaveCount) {
        super(content, page.getTotalElements(), page.getTotalPages(), page.getNumber(), page.getSize());
        this.activeCount = activeCount;
        this.onLeaveCount = onLeaveCount;
    }
}
