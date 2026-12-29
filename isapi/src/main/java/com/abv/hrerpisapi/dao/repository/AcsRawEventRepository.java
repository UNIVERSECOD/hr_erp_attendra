package com.abv.hrerpisapi.dao.repository;

import com.abv.hrerpisapi.dao.entity.AcsRawEventEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AcsRawEventRepository extends JpaRepository<AcsRawEventEntity, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<AcsRawEventEntity> {

    @Query(value = """
            WITH inserted AS (
                INSERT INTO acs_raw_events (device_id, serial_no, event_time, major_event_type,
                    sub_event_type, employee_no_string, card_no, raw_json)
                VALUES (:device, :serial, :time, :major, :minor, :employee, :card, :payload)
                ON CONFLICT (device_id, serial_no) DO NOTHING RETURNING id)
            SELECT id FROM inserted
            """, nativeQuery = true)
    java.util.Optional<Long> insertIfNew(@Param("device") Long deviceId, @Param("serial") long serial,
            @Param("time") java.time.OffsetDateTime time, @Param("major") int major, @Param("minor") int minor,
            @Param("employee") String employee, @Param("card") String card, @Param("payload") String payload);

    @Query("""
            select e from AcsRawEventEntity e
            where (:deviceId is null or e.deviceId = :deviceId)
              and (:major is null or e.majorEventType = :major)
              and (:minor is null or e.subEventType = :minor)
            order by e.eventTime desc
            """)
    List<AcsRawEventEntity> findRecent(
            @Param("deviceId") Long deviceId,
            @Param("major") Integer major,
            @Param("minor") Integer minor,
            Pageable pageable
    );
}
