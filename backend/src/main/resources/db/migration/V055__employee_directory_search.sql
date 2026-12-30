-- Live, read-only search projection. A person with several areas or terminals still has one row.
CREATE VIEW employee_directory_search AS
SELECT e.id, e.tenant_id,
       lower(translate(concat_ws(' ',
           e.first_name, e.last_name, e.father_name, concat_ws(' ', e.last_name, e.first_name),
           e.employee_id, e.device_employee_no, e.personal_code, e.fin_number, e.serial_number,
           e.card_id, e.face_id, e.mobile_phone, e.email, e.address, e.emergency_contact,
           e.contract_number, e.group_name, e.salary, e.hourly_rate, e.allowance, e.notes,
           e.created_at, e.updated_at, e.birth_date, e.hire_date, e.contract_end_date, e.leave_balance_start_date,
           to_char(e.birth_date, 'DD.MM.YYYY'), to_char(e.hire_date, 'DD.MM.YYYY'),
           to_char(e.contract_end_date, 'DD.MM.YYYY'), to_char(e.leave_balance_start_date, 'DD.MM.YYYY'),
           e.annual_leave_duration, e.annual_leave_balance, e.annual_leave_balance + e.legacy_leave_balance_offset, e.gender, e.employment_status, e.shift_type,
           CASE upper(e.gender) WHEN 'MALE' THEN 'Kişi' WHEN 'FEMALE' THEN 'Qadın' END,
           CASE e.employment_status WHEN 'ACTIVE' THEN 'Aktiv' WHEN 'INACTIVE' THEN 'Deaktiv'
               WHEN 'ON_LEAVE' THEN 'Məzuniyyətdə' WHEN 'TERMINATED' THEN 'İşdən çıxarılıb' END,
           CASE WHEN upper(e.shift_type) IN ('MORNING','NIGHT','STANDARD') THEN 'Standart Növbə'
               WHEN upper(e.shift_type) IN ('FLEXIBLE','FIRST_ENTRY','SERBEST','FREE_SHIFT','FREE') THEN 'Sərbəst Növbə' END,
           d.department_name, p.position_name, t.name, e.area, b.name, b.code,
           (SELECT string_agg(concat_ws(' ', area.name, area.code), ' ')
              FROM employee_areas a JOIN branches area ON area.id = a.branch_id AND area.tenant_id = a.tenant_id
             WHERE a.employee_id = e.id AND a.tenant_id = e.tenant_id),
           (SELECT string_agg(concat_ws(' ', device.device_name, door.name), ' ')
              FROM employee_device_access a JOIN device_configs device ON device.id = a.device_config_id AND device.tenant_id = a.tenant_id
              LEFT JOIN doors door ON door.id = device.door_id AND door.tenant_id = a.tenant_id
             WHERE a.employee_id = e.id AND a.tenant_id = e.tenant_id)
       ), 'ƏĞÇÖŞÜİIı', 'əğçöşüiii')) AS search_text,
       (SELECT string_agg(v.plate, ' ') FROM employee_vehicle_plates v
         WHERE v.employee_id = e.id AND v.tenant_id = e.tenant_id AND v.valid_until IS NULL) AS vehicle_plates
FROM employees e
LEFT JOIN departments d ON d.id = e.department_id AND d.tenant_id = e.tenant_id
LEFT JOIN positions p ON p.id = e.position_id AND p.tenant_id = e.tenant_id
LEFT JOIN timetables t ON t.id = e.timetable_id AND t.tenant_id = e.tenant_id
LEFT JOIN branches b ON b.id = e.branch_id AND b.tenant_id = e.tenant_id;
