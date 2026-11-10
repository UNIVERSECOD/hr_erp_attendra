package com.abv.hrerpisapi.controller;

import com.abv.hrerpisapi.service.AnprEventStore;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class AnprEventController {
    private final AnprEventStore events;

    @GetMapping("/api/anpr/events")
    public List<AnprEventStore.Capture> read(
            @RequestHeader("X-Allowed-Device-Ids") String scope,
            @RequestParam long deviceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime end,
            @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "500") int limit) {
        boolean allowed = Arrays.stream(scope.split(",")).map(String::trim)
                .anyMatch(Long.toString(deviceId)::equals);
        if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (deviceId <= 0 || afterId < 0 || limit < 1 || limit > 500 || end.isBefore(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return events.read(deviceId, start, end, afterId, limit);
    }
}
