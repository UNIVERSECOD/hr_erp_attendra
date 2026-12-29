package com.hic.service;

import com.hic.exception.BadRequestException;
import com.hic.model.FaceData;
import com.hic.repository.FaceDataRepository;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmployeeFaceImageService {

    public static final long MAX_FACE_IMAGE_SIZE_BYTES = 5L * 1024L * 1024L;
    public static final String FACE_IMAGE_SIZE_ERROR =
            "Profil şəkli 5 MB-dan böyük ola bilməz. Daha kiçik şəkil seçin.";

    private final FaceDataRepository faceDataRepository;

    @Value("${app.face-images.dir:uploads/faces}")
    private String faceImagesDir;

    @Transactional
    public void saveFaceImage(Long employeeId, MultipartFile file) {
        if (employeeId == null || file == null || file.isEmpty()) {
            return;
        }
        validateFaceImage(file);
        lockEmployee(employeeId);

        String extension = resolveExtension(file);
        String fileName = "emp-" + employeeId + "-" + UUID.randomUUID() + "." + extension;
        Path targetDir = Paths.get(faceImagesDir).toAbsolutePath().normalize();
        Path targetFile = targetDir.resolve(fileName).normalize();

        if (!targetFile.startsWith(targetDir)) {
            throw new IllegalStateException("Invalid target path for employee face image");
        }

        try {
            Files.createDirectories(targetDir);
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store employee face image", e);
        }

        FaceData faceData = new FaceData();
        faceData.setEmployeeId(employeeId);
        faceData.setFaceId(UUID.randomUUID().toString());
        faceData.setFaceImageUrl(fileName);
        faceData.setStatus("ACTIVE");
        faceDataRepository.save(faceData);
    }

    public void validateFaceImage(MultipartFile file) {
        if (file != null && file.getSize() > MAX_FACE_IMAGE_SIZE_BYTES) {
            throw new BadRequestException(FACE_IMAGE_SIZE_ERROR);
        }
    }

    @Transactional
    public void saveFaceImageBytes(Long employeeId, byte[] bytes, String extensionHint) {
        if (employeeId == null || bytes == null || bytes.length == 0) {
            return;
        }
        lockEmployee(employeeId);
        writeFaceImageBytes(employeeId, bytes, extensionHint);
    }

    /** A second import or a manual photo may have committed while the terminal was being read. */
    @Transactional
    public boolean saveImportedFaceIfAbsent(Long employeeId, byte[] bytes) {
        lockEmployee(employeeId);
        if (hasFaceImage(employeeId)) return false;
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_FACE_IMAGE_SIZE_BYTES) {
            throw new BadRequestException("Terminal şəkli boşdur və ya ölçü həddini keçir.");
        }
        writeFaceImageBytes(employeeId, bytes, "jpg");
        return true;
    }

    private void lockEmployee(Long employeeId) {
        faceDataRepository.lockEmployee(employeeId, TenantContext.getTenantId()).orElseThrow(
                () -> new BadRequestException("Əməkdaş tapılmadı."));
    }

    private void writeFaceImageBytes(Long employeeId, byte[] bytes, String extensionHint) {
        String extension = resolveExtension(extensionHint);
        String fileName = "emp-" + employeeId + "-" + UUID.randomUUID() + "." + extension;
        Path targetDir = Paths.get(faceImagesDir).toAbsolutePath().normalize();
        Path targetFile = targetDir.resolve(fileName).normalize();

        if (!targetFile.startsWith(targetDir)) {
            throw new IllegalStateException("Invalid target path for employee face image");
        }

        try {
            Files.createDirectories(targetDir);
            Files.write(targetFile, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store employee face image", e);
        }

        FaceData faceData = new FaceData();
        faceData.setEmployeeId(employeeId);
        faceData.setFaceId(UUID.randomUUID().toString());
        faceData.setFaceImageUrl(fileName);
        faceData.setStatus("ACTIVE");
        faceDataRepository.save(faceData);
    }

    public Optional<String> getLatestEmployeeFacePublicUrl(Long employeeId) {
        return getLatestFaceImage(employeeId)
                .map(faceImage -> "/api/faces/employee/" + employeeId + "/image");
    }

    public boolean hasFaceImage(Long employeeId) {
        if (employeeId == null) {
            return false;
        }
        return getLatestFaceImage(employeeId).isPresent();
    }

    public Optional<FaceImageData> getLatestFaceImage(Long employeeId) {
        return faceDataRepository.findTopByEmployeeIdOrderByCreatedAtDesc(employeeId)
                .flatMap(this::toFaceImageData);
    }

    public void deleteFaceImages(Long employeeId) {
        if (employeeId == null) {
            return;
        }

        List<FaceData> faceDataList = faceDataRepository.findByEmployeeId(employeeId);
        if (faceDataList.isEmpty()) {
            return;
        }

        Path targetDir = Paths.get(faceImagesDir).toAbsolutePath().normalize();
        for (FaceData faceData : faceDataList) {
            if (!StringUtils.hasText(faceData.getFaceImageUrl())) {
                continue;
            }
            Path filePath = targetDir.resolve(faceData.getFaceImageUrl()).normalize();
            if (filePath.startsWith(targetDir)) {
                try {
                    Files.deleteIfExists(filePath);
                } catch (IOException ignored) {
                }
            }
        }
        faceDataRepository.deleteAll(faceDataList);
    }

    private Optional<FaceImageData> toFaceImageData(FaceData faceData) {
        if (!StringUtils.hasText(faceData.getFaceImageUrl())) {
            return Optional.empty();
        }

        Path targetDir = Paths.get(faceImagesDir).toAbsolutePath().normalize();
        Path filePath = targetDir.resolve(faceData.getFaceImageUrl()).normalize();

        if (!filePath.startsWith(targetDir) || !Files.exists(filePath)) {
            return Optional.empty();
        }

        String fileName = filePath.getFileName().toString().toLowerCase();
        String contentType;
        if (fileName.endsWith(".png")) {
            contentType = "image/png";
        } else if (fileName.endsWith(".webp")) {
            contentType = "image/webp";
        } else {
            contentType = "image/jpeg";
        }

        return Optional.of(new FaceImageData(filePath, contentType));
    }

    private String resolveExtension(MultipartFile file) {
        String contentType = file.getContentType();
        if ("image/png".equalsIgnoreCase(contentType)) {
            return "png";
        }
        if ("image/webp".equalsIgnoreCase(contentType)) {
            return "webp";
        }
        String original = file.getOriginalFilename();
        if (StringUtils.hasText(original) && original.contains(".")) {
            String ext = original.substring(original.lastIndexOf('.') + 1).toLowerCase();
            if (ext.matches("[a-z0-9]{2,5}")) {
                return ext;
            }
        }
        return "jpg";
    }

    private String resolveExtension(String extensionHint) {
        if (!StringUtils.hasText(extensionHint)) {
            return "jpg";
        }
        String ext = extensionHint.toLowerCase();
        if (ext.startsWith(".")) {
            ext = ext.substring(1);
        }
        if (ext.matches("[a-z0-9]{2,5}")) {
            return ext;
        }
        return "jpg";
    }

    public record FaceImageData(Path path, String contentType) {
    }
}
