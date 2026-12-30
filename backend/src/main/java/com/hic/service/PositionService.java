package com.hic.service;

import com.hic.dto.PositionDTO;
import com.hic.exception.ResourceNotFoundException;
import com.hic.model.Position;
import com.hic.repository.DepartmentRepository;
import com.hic.repository.EmployeeRepository;
import com.hic.repository.PositionRepository;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PositionService {

    private final PositionRepository positionRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final UserScopeService userScopeService;

    public List<PositionDTO> getAll() {
        Long tenantId = TenantContext.getTenantId();
        List<Position> positions = tenantId != null
                ? positionRepository.findByTenantId(tenantId)
                : positionRepository.findAll();
        Long branchId = userScopeService.resolveBranchScope(null);
        return positions.stream().map(position -> toDTO(position, branchId)).collect(Collectors.toList());
    }

    public List<PositionDTO> getByDepartment(Long departmentId) {
        Long tenantId = TenantContext.getTenantId();
        List<Position> positions = tenantId != null
                ? positionRepository.findByTenantIdAndDepartmentId(tenantId, departmentId)
                : positionRepository.findByDepartmentId(departmentId);
        Long branchId = userScopeService.resolveBranchScope(null);
        return positions.stream().map(position -> toDTO(position, branchId)).collect(Collectors.toList());
    }

    public PositionDTO getById(Long id) {
        return toDTO(requirePosition(id));
    }

    @Transactional
    public PositionDTO create(PositionDTO dto) {
        requireDepartment(dto.getDepartmentId());
        Position position = new Position();
        position.setPositionName(dto.getPositionName());
        position.setDescription(dto.getDescription());
        position.setDepartmentId(dto.getDepartmentId());
        Long tenantId = TenantContext.getTenantId();
        if (tenantId != null) position.setTenantId(tenantId);
        return toDTO(positionRepository.save(position));
    }

    @Transactional
    public PositionDTO update(Long id, PositionDTO dto) {
        Position position = requirePosition(id);
        if (dto.getDepartmentId() != null) requireDepartment(dto.getDepartmentId());
        position.setPositionName(dto.getPositionName());
        position.setDescription(dto.getDescription());
        if (dto.getDepartmentId() != null) {
            position.setDepartmentId(dto.getDepartmentId());
        }
        return toDTO(positionRepository.save(position));
    }

    @Transactional
    public void delete(Long id) {
        requirePosition(id);
        positionRepository.deleteById(id);
    }

    private Position requirePosition(Long id) {
        Long tenantId = TenantContext.getTenantId();
        return positionRepository.findById(id)
                .filter(position -> tenantId != null && tenantId.equals(position.getTenantId()))
                .orElseThrow(() -> new ResourceNotFoundException("Position", id));
    }

    private void requireDepartment(Long id) {
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null || id == null || departmentRepository.findById(id)
                .filter(department -> tenantId.equals(department.getTenantId())).isEmpty()) {
            throw new ResourceNotFoundException("Department", id);
        }
    }

    private PositionDTO toDTO(Position position) {
        return toDTO(position, userScopeService.resolveBranchScope(null));
    }

    private PositionDTO toDTO(Position position, Long branchId) {
        PositionDTO dto = new PositionDTO();
        dto.setId(position.getId());
        dto.setPositionName(position.getPositionName());
        dto.setDescription(position.getDescription());
        dto.setDepartmentId(position.getDepartmentId());
        dto.setCreatedAt(position.getCreatedAt());

        if (position.getDepartmentId() != null) {
            departmentRepository.findById(position.getDepartmentId())
                    .ifPresent(d -> dto.setDepartmentName(d.getDepartmentName()));
        }

        dto.setEmployeeCount(employeeRepository.countCurrentStaff(TenantContext.getTenantId(), null, position.getId(), branchId));

        return dto;
    }
}
