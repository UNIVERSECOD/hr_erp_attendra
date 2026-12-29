package com.abv.hrerpisapi.dao.repository;

import com.abv.hrerpisapi.dao.entity.DeviceCursorEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;

public interface DeviceCursorRepository extends JpaRepository<DeviceCursorEntity, Long> {
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO device_cursors (device_id, last_serial_no, online, last_poll_time)
            VALUES (:id, 0, :online, CASE WHEN :online THEN clock_timestamp() END)
            ON CONFLICT (device_id) DO UPDATE SET online = excluded.online,
                last_poll_time = greatest(device_cursors.last_poll_time, excluded.last_poll_time)
            """, nativeQuery = true)
    void recordContact(@Param("id") Long deviceId, @Param("online") boolean online);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE device_cursors SET history_start = :start, history_through = :through
            WHERE device_id = :id
            """, nativeQuery = true)
    void recordHistoryWindow(@Param("id") Long deviceId, @Param("start") OffsetDateTime start,
            @Param("through") OffsetDateTime through);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO device_cursors (device_id, last_serial_no, last_event_time) VALUES (:id, :serial, :time)
            ON CONFLICT (device_id) DO UPDATE SET
                last_serial_no = greatest(device_cursors.last_serial_no, excluded.last_serial_no),
                last_event_time = greatest(device_cursors.last_event_time, excluded.last_event_time)
            """, nativeQuery = true)
    void advance(@Param("id") Long deviceId, @Param("serial") long serial, @Param("time") OffsetDateTime time);
}
