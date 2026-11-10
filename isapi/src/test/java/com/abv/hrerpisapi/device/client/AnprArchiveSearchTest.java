package com.abv.hrerpisapi.device.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnprArchiveSearchTest {
    private static final OffsetDateTime START = OffsetDateTime.parse("2026-10-01T00:00:00+04:00");

    @Test
    void readsEveryPageWithOneSearchIdAndUsesVehiclePictureTrack() throws Exception {
        var requests = new ArrayList<String>();
        var rows = AnprArchiveSearch.read(START, START.plusDays(1), xml -> {
            requests.add(xml);
            String id = xml.substring(xml.indexOf("<searchID>") + 10, xml.indexOf("</searchID>"));
            return response(id, requests.size() == 1 ? "MORE" : "OK",
                    requests.size() == 1 ? "10-AB-123" : "99-ZZ-321");
        });
        assertThat(rows).extracting(AnprArchiveSearch.Capture::plate).containsExactly("10-AB-123", "99-ZZ-321");
        assertThat(requests.get(0)).contains("<trackID>103</trackID>", "<searchResultPostion>0</searchResultPostion>",
                "2026-09-30T20:00:00Z");
        assertThat(requests.get(1)).contains("<searchResultPostion>1</searchResultPostion>");
    }

    @Test
    void rejectsRepeatedPageRatherThanReportingPartialSuccess() {
        assertThatThrownBy(() -> AnprArchiveSearch.read(START, START.plusDays(1), xml -> {
            String id = xml.substring(xml.indexOf("<searchID>") + 10, xml.indexOf("</searchID>"));
            return response(id, "MORE", "10-AB-123");
        })).isInstanceOf(IOException.class).hasMessageContaining("repeated");
    }

    @Test
    void readsDocumentedVehicleRecognitionVariant() throws Exception {
        UUID id = UUID.randomUUID();
        var page = AnprArchiveSearch.parse("""
                <VehicleRecognitionSearchResult xmlns="http://www.isapi.org/ver20/XMLSchema">
                 <searchID>%s</searchID><responseStatusStrg>OK</responseStatusStrg>
                 <VehicleModeList><VehicleMode><captureTime>2026-10-01T08:30:00+04:00</captureTime>
                 <licensePlate>10-AB-123</licensePlate></VehicleMode></VehicleModeList>
                </VehicleRecognitionSearchResult>
                """.formatted(id), id);
        assertThat(page.captures()).hasSize(1);
        assertThat(page.captures().get(0).plate()).isEqualTo("10-AB-123");
    }

    private String response(String id, String status, String plate) {
        return """
                <CMSearchResult xmlns="http://www.isapi.org/ver20/XMLSchema">
                <searchID>%s</searchID><responseStatusStrg>%s</responseStatusStrg>
                <matchList><searchMatchItem><timeSpan><startTime>2026-10-01T04:30:00Z</startTime></timeSpan>
                <plateNo>%s</plateNo></searchMatchItem></matchList>
                </CMSearchResult>
                """.formatted(id, status, plate);
    }
}
