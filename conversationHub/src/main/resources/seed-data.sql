-- Conversation Hub sample seed data
-- Inserts at least 10 rows into each table.
-- Run manually against MySQL: mysql -u root -p conversation_hub < conversationHub/src/main/resources/seed-data.sql
-- Default seeded user password (bcrypt): Password123!
-- Adjust IDs/dates as needed for your environment.

SET FOREIGN_KEY_CHECKS = 0;

-- 1) app_role (10)
INSERT INTO app_role (id, name, description, created_at) VALUES
(1,'SEEKER','Service seeker role','2026-01-01 08:00:00'),
(2,'MAIN_ADMIN','Main administrator role','2026-01-01 08:00:00'),
(3,'CENTER_MANAGER','Institution center manager','2026-01-01 08:00:00'),
(4,'APPOINTMENT_OFFICER','Institution appointment officer','2026-01-01 08:00:00'),
(5,'INSTITUTIONAL_PROVIDER','Provider under institution','2026-01-01 08:00:00'),
(6,'INDEPENDENT_PROVIDER','Independent provider','2026-01-01 08:00:00'),
(7,'SUPPORT_AGENT','Support agent role','2026-01-01 08:00:00'),
(8,'AUDITOR','Audit reviewer role','2026-01-01 08:00:00'),
(9,'CONTENT_EDITOR','Content editor role','2026-01-01 08:00:00'),
(10,'GUEST','Guest role','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE name=VALUES(name), description=VALUES(description);

-- 2) app_setting (10)
INSERT INTO app_setting (id, setting_key, setting_value, updated_at) VALUES
(1,'default_language','EN','2026-01-01 08:00:00'),
(2,'booking_response_hours','24','2026-01-01 08:00:00'),
(3,'platform_name','Conversation Hub','2026-01-01 08:00:00'),
(4,'support_email','support@conversationhub.local','2026-01-01 08:00:00'),
(5,'support_phone','+255700000001','2026-01-01 08:00:00'),
(6,'max_booking_lead_days','90','2026-01-01 08:00:00'),
(7,'audit_retention_days','365','2026-01-01 08:00:00'),
(8,'allow_self_registration','true','2026-01-01 08:00:00'),
(9,'maintenance_mode','false','2026-01-01 08:00:00'),
(10,'default_timezone','Africa/Dar_es_Salaam','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value), updated_at=VALUES(updated_at);

-- 3) service (10)
INSERT INTO service (id, category, service_type, duration_minutes, charge_information, active, created_at) VALUES
(1,'COUNSELLING_COMFORTING','Individual Counselling',60,'Free','','2026-01-01 08:00:00'),
(2,'HEALTHCARE','General Consultation',30,'TZS 20,000','','2026-01-01 08:00:00'),
(3,'PASTORAL','Pastoral Guidance',45,'Free','','2026-01-01 08:00:00'),
(4,'INSTITUTIONAL','Academic Advising',30,'Free','','2026-01-01 08:00:00'),
(5,'HEALTHCARE','Mental Health Session',60,'TZS 30,000','','2026-01-01 08:00:00'),
(6,'COUNSELLING_COMFORTING','Family Counselling',75,'TZS 25,000','','2026-01-01 08:00:00'),
(7,'INSTITUTIONAL','Career Guidance',45,'Free','','2026-01-01 08:00:00'),
(8,'PASTORAL','Prayer Session',30,'Free','','2026-01-01 08:00:00'),
(9,'HEALTHCARE','Nutrition Consultation',40,'TZS 15,000','','2026-01-01 08:00:00'),
(10,'COUNSELLING_COMFORTING','Peer Support Session',50,'Free','','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE service_type=VALUES(service_type), active=VALUES(active);

-- 4) institution (10) - manager_user_id set later
INSERT INTO institution (id, name, type, location, status, manager_user_id, contact_phone, contact_email, contact_address, created_at, updated_at) VALUES
(1,'Hope Care Center','HEALTHCARE','Dar es Salaam','APPROVED',NULL,'+255710000001','hope@institutions.local','Masaki, Dar es Salaam','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(2,'Grace Counselling Institute','OTHER','Arusha','APPROVED',NULL,'+255710000002','grace@institutions.local','Njiro, Arusha','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(3,'Mwanza Wellness Hub','HEALTHCARE','Mwanza','APPROVED',NULL,'+255710000003','mwanza@institutions.local','Ilemela, Mwanza','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(4,'Dodoma Community Center','GOVERNMENT','Dodoma','APPROVED',NULL,'+255710000004','dodoma@institutions.local','CBD, Dodoma','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(5,'St. Light Pastoral Centre','OTHER','Mbeya','APPROVED',NULL,'+255710000005','stlight@institutions.local','Iyunga, Mbeya','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(6,'Tanga Education Support','EDUCATION','Tanga','APPROVED',NULL,'+255710000006','tanga@institutions.local','Nguvumali, Tanga','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(7,'Morogoro Health Services','HEALTHCARE','Morogoro','PENDING',NULL,'+255710000007','morogoro@institutions.local','Kihonda, Morogoro','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(8,'Zanzibar Care Point','COMPANY','Zanzibar','APPROVED',NULL,'+255710000008','zanzibar@institutions.local','Mlandege, Zanzibar','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(9,'Kilimanjaro Support Centre','OTHER','Moshi','APPROVED',NULL,'+255710000009','kili@institutions.local','Shanty Town, Moshi','2026-01-01 08:00:00','2026-01-01 08:00:00'),
(10,'Iringa Family Services','GOVERNMENT','Iringa','APPROVED',NULL,'+255710000010','iringa@institutions.local','Gangilonga, Iringa','2026-01-01 08:00:00','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE name=VALUES(name), status=VALUES(status), updated_at=VALUES(updated_at);

-- 5) app_user (10) - institution_id/provider_id set later
-- Password for all seeded users: Password123!
INSERT INTO app_user (id, name, phone, email, password_hash, account_type, verified, role_id, institution_id, provider_id, consent_given, consent_at, active, booking_restricted_until, created_at, updated_at) VALUES
(1,'Amina Juma','+255720000001','amina.seeker@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','SEEKER',b'1',1,NULL,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(2,'Admin User','+255720000002','admin@conversationhub.local','$2b$10$IDD4o28hXBXlvBrUNL4o3ekDdnsHaKGMQKMgCgP30gHpqk5Xv5SPi','MAIN_ADMIN',b'1',2,NULL,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(3,'John Manager','+255720000003','manager@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','CENTER_MANAGER',b'1',3,1,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(4,'Grace Officer','+255720000004','officer@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','APPOINTMENT_OFFICER',b'1',4,1,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(5,'Peter Provider','+255720000005','provider.inst@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','INSTITUTIONAL_PROVIDER',b'1',5,1,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(6,'Neema Independent','+255720000006','provider.ind@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','INDEPENDENT_PROVIDER',b'1',6,NULL,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(7,'David Seeker','+255720000007','david.seeker@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','SEEKER',b'1',1,NULL,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(8,'Sarah Manager','+255720000008','sarah.manager@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','CENTER_MANAGER',b'1',3,2,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(9,'Joseph Provider','+255720000009','joseph.provider@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','INSTITUTIONAL_PROVIDER',b'1',5,2,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(10,'Fatuma Seeker','+255720000010','fatuma.seeker@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','SEEKER',b'1',1,NULL,NULL,b'1','2026-01-01 08:00:00',b'1',NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE name=VALUES(name), email=VALUES(email), password_hash=VALUES(password_hash), updated_at=VALUES(updated_at);

-- Link institution managers
UPDATE institution SET manager_user_id=3 WHERE id=1;
UPDATE institution SET manager_user_id=8 WHERE id=2;
UPDATE institution SET manager_user_id=3 WHERE id=3;
UPDATE institution SET manager_user_id=8 WHERE id=4;
UPDATE institution SET manager_user_id=3 WHERE id=5;
UPDATE institution SET manager_user_id=8 WHERE id=6;
UPDATE institution SET manager_user_id=3 WHERE id=7;
UPDATE institution SET manager_user_id=8 WHERE id=8;
UPDATE institution SET manager_user_id=3 WHERE id=9;
UPDATE institution SET manager_user_id=8 WHERE id=10;

-- 6) provider (10)
INSERT INTO provider (id, name, specialisation, service_mode, verification_status, active, published, pending_reverification, response_deadline_hours, cancellation_rule, min_lead_time_hours, cancellation_cutoff_hours, no_show_rule, no_show_restriction_hours, institution_id, service_id, user_id, location, identity_details, qualifications, pending_name, pending_specialisation, pending_identity_details, pending_qualifications, pending_location, pending_service_mode, pending_service_id, created_at, updated_at) VALUES
(1,'Peter Provider','Family Counselling','BOTH','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,1,1,5,'Dar es Salaam','ID-PRV-001','BSc Counselling',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(2,'Neema Independent','Mental Wellness','REMOTE','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 12 hours before appointment.',1,12,'No-show may restrict bookings for 12 hours.',12,NULL,5,6,'Arusha','ID-PRV-002','MSc Psychology',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(3,'Joseph Provider','Career Guidance','IN_PERSON','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,2,7,9,'Arusha','ID-PRV-003','BA Education',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(4,'Dr. Asha Mollel','General Medicine','IN_PERSON','VERIFIED',b'1',b'1',b'0',12,'Cancel at least 24 hours before appointment.',4,24,'No-show may restrict bookings for 48 hours.',48,3,2,NULL,'Mwanza','ID-PRV-004','MD',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(5,'Rev. Daniel Kileo','Pastoral Care','BOTH','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 6 hours before appointment.',1,6,'No-show may restrict bookings for 12 hours.',12,5,3,NULL,'Mbeya','ID-PRV-005','BD Theology',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(6,'Mary Kimaro','Nutrition','REMOTE','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,8,9,NULL,'Zanzibar','ID-PRV-006','BSc Nutrition',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(7,'Hassan Ally','Academic Advising','IN_PERSON','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,6,4,NULL,'Tanga','ID-PRV-007','MEd',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(8,'Rehema Said','Peer Support','BOTH','PENDING',b'1',b'0',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,9,10,NULL,'Moshi','ID-PRV-008','Diploma Counselling',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(9,'James Mushi','Family Therapy','IN_PERSON','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 24 hours before appointment.',2,24,'No-show may restrict bookings for 24 hours.',24,10,6,NULL,'Iringa','ID-PRV-009','MA Counselling',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00'),
(10,'Lucy Paulo','Prayer and Support','REMOTE','VERIFIED',b'1',b'1',b'0',24,'Cancel at least 12 hours before appointment.',1,12,'No-show may restrict bookings for 12 hours.',12,4,8,NULL,'Dodoma','ID-PRV-010','BA Theology',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-01-01 08:00:00','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE name=VALUES(name), verification_status=VALUES(verification_status), updated_at=VALUES(updated_at);

-- Link provider users
UPDATE app_user SET provider_id=1 WHERE id=5;
UPDATE app_user SET provider_id=2 WHERE id=6;
UPDATE app_user SET provider_id=3 WHERE id=9;

-- 7) availability_slot (10)
INSERT INTO availability_slot (id, provider_id, start_time, end_time, capacity, booked_count, blocked, created_at) VALUES
(1,1,'2026-12-10 09:00:00','2026-12-10 10:00:00',1,1,b'0','2026-01-01 08:00:00'),
(2,2,'2026-12-10 11:00:00','2026-12-10 12:00:00',1,1,b'0','2026-01-01 08:00:00'),
(3,3,'2026-12-11 09:00:00','2026-12-11 09:45:00',1,1,b'0','2026-01-01 08:00:00'),
(4,4,'2026-12-11 10:00:00','2026-12-11 10:30:00',2,1,b'0','2026-01-01 08:00:00'),
(5,5,'2026-12-12 14:00:00','2026-12-12 14:45:00',1,1,b'0','2026-01-01 08:00:00'),
(6,6,'2026-12-12 15:00:00','2026-12-12 15:40:00',1,1,b'0','2026-01-01 08:00:00'),
(7,7,'2026-12-13 08:00:00','2026-12-13 08:30:00',1,1,b'0','2026-01-01 08:00:00'),
(8,8,'2026-12-13 09:00:00','2026-12-13 09:50:00',1,1,b'0','2026-01-01 08:00:00'),
(9,9,'2026-12-14 10:00:00','2026-12-14 11:15:00',1,1,b'0','2026-01-01 08:00:00'),
(10,10,'2026-12-14 13:00:00','2026-12-14 13:30:00',1,1,b'0','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE booked_count=VALUES(booked_count), blocked=VALUES(blocked);

-- 8) slot_recurrence (10)
INSERT INTO slot_recurrence (id, provider_id, day_of_week, start_time, end_time, capacity, valid_from, valid_until, created_at) VALUES
(1,1,1,'09:00:00','10:00:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(2,2,2,'11:00:00','12:00:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(3,3,3,'09:00:00','09:45:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(4,4,4,'10:00:00','10:30:00',2,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(5,5,5,'14:00:00','14:45:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(6,6,1,'15:00:00','15:40:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(7,7,2,'08:00:00','08:30:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(8,8,3,'09:00:00','09:50:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(9,9,4,'10:00:00','11:15:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00'),
(10,10,5,'13:00:00','13:30:00',1,'2026-12-01','2027-03-01','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE capacity=VALUES(capacity), valid_until=VALUES(valid_until);

-- 9) booking (10)
INSERT INTO booking (id, seeker_user_id, provider_id, service_id, slot_id, status, submitted_at, expires_at, decided_at, withdrawn_at, cancelled_at, expired_at, decision_reason, attendee_name, relationship, booking_for_other, message, response_deadline_hours, cancellation_rule, capacity_held, updated_at) VALUES
(1,1,1,1,1,'PENDING','2026-12-01 08:00:00','2026-12-02 08:00:00',NULL,NULL,NULL,NULL,NULL,'Amina Juma','Self',b'0','Need counselling support',24,'Cancel at least 24 hours before appointment.',b'1','2026-12-01 08:00:00'),
(2,7,2,5,2,'CONFIRMED','2026-12-01 09:00:00','2026-12-02 09:00:00','2026-12-01 10:00:00',NULL,NULL,NULL,'Approved','David Seeker','Self',b'0','Mental health check-in',24,'Cancel at least 12 hours before appointment.',b'1','2026-12-01 10:00:00'),
(3,10,3,7,3,'COMPLETED','2026-12-01 10:00:00','2026-12-02 10:00:00','2026-12-01 11:00:00',NULL,NULL,NULL,'Completed','Fatuma Seeker','Self',b'0','Career guidance session',24,'Cancel at least 24 hours before appointment.',b'0','2026-12-11 10:00:00'),
(4,1,4,2,4,'CANCELLED','2026-12-02 08:00:00','2026-12-03 08:00:00','2026-12-02 09:00:00',NULL,'2026-12-02 09:30:00',NULL,'Cancelled by seeker','Amina Juma','Self',b'0','General consultation',12,'Cancel at least 24 hours before appointment.',b'0','2026-12-02 09:30:00'),
(5,7,5,3,5,'REJECTED','2026-12-02 10:00:00','2026-12-03 10:00:00','2026-12-02 11:00:00',NULL,NULL,NULL,'Provider unavailable','David Seeker','Self',b'0','Pastoral guidance',24,'Cancel at least 6 hours before appointment.',b'0','2026-12-02 11:00:00'),
(6,10,6,9,6,'CONFIRMED','2026-12-03 08:00:00','2026-12-04 08:00:00','2026-12-03 09:00:00',NULL,NULL,NULL,'Approved','Fatuma Seeker','Self',b'0','Nutrition consultation',24,'Cancel at least 24 hours before appointment.',b'1','2026-12-03 09:00:00'),
(7,1,7,4,7,'WITHDRAWN','2026-12-03 09:00:00','2026-12-04 09:00:00',NULL,'2026-12-03 10:00:00',NULL,NULL,'Withdrawn by seeker','Amina Juma','Self',b'0','Academic advising',24,'Cancel at least 24 hours before appointment.',b'0','2026-12-03 10:00:00'),
(8,7,8,10,8,'PENDING','2026-12-04 08:00:00','2026-12-05 08:00:00',NULL,NULL,NULL,NULL,NULL,'David Seeker','Self',b'0','Peer support',24,'Cancel at least 24 hours before appointment.',b'1','2026-12-04 08:00:00'),
(9,10,9,6,9,'NO_SHOW','2026-12-04 09:00:00','2026-12-05 09:00:00','2026-12-04 10:00:00',NULL,NULL,NULL,'Marked no-show','Fatuma Seeker','Self',b'0','Family therapy',24,'Cancel at least 24 hours before appointment.',b'0','2026-12-14 12:00:00'),
(10,1,10,8,10,'EXPIRED','2026-12-05 08:00:00','2026-12-06 08:00:00',NULL,NULL,NULL,'2026-12-06 08:01:00','Expired automatically','Amina Juma','Self',b'0','Prayer session',24,'Cancel at least 12 hours before appointment.',b'0','2026-12-06 08:01:00')
ON DUPLICATE KEY UPDATE status=VALUES(status), updated_at=VALUES(updated_at);

-- 10) reschedule_request (10)
INSERT INTO reschedule_request (id, booking_id, new_slot_id, status, reason, decision_reason, requested_at, decided_at, capacity_held) VALUES
(1,1,2,'PENDING','Need a later time',NULL,'2026-12-01 12:00:00',NULL,b'1'),
(2,2,3,'APPROVED','Schedule conflict','Approved','2026-12-01 13:00:00','2026-12-01 14:00:00',b'0'),
(3,3,4,'REJECTED','Want different day','Slot unavailable','2026-12-01 14:00:00','2026-12-01 15:00:00',b'0'),
(4,4,5,'PENDING','Travel issue',NULL,'2026-12-02 12:00:00',NULL,b'1'),
(5,5,6,'REJECTED','Provider unavailable','Rejected','2026-12-02 13:00:00','2026-12-02 14:00:00',b'0'),
(6,6,7,'APPROVED','Need earlier slot','Approved','2026-12-03 12:00:00','2026-12-03 13:00:00',b'0'),
(7,7,8,'PENDING','Personal reason',NULL,'2026-12-03 13:00:00',NULL,b'1'),
(8,8,9,'PENDING','Work conflict',NULL,'2026-12-04 12:00:00',NULL,b'1'),
(9,9,10,'REJECTED','Missed appointment','Not applicable','2026-12-04 13:00:00','2026-12-04 14:00:00',b'0'),
(10,10,1,'PENDING','Request new slot',NULL,'2026-12-05 12:00:00',NULL,b'1')
ON DUPLICATE KEY UPDATE status=VALUES(status), decision_reason=VALUES(decision_reason);

-- 11) notification (10)
INSERT INTO notification (id, user_id, booking_id, message_key, is_read, created_at, language_code) VALUES
(1,1,1,'notification.booking.submitted',b'0','2026-12-01 08:01:00','EN'),
(2,7,2,'notification.booking.confirmed',b'1','2026-12-01 10:01:00','EN'),
(3,10,3,'notification.booking.completed',b'1','2026-12-11 10:01:00','EN'),
(4,1,4,'notification.booking.cancelled',b'1','2026-12-02 09:31:00','EN'),
(5,7,5,'notification.booking.rejected',b'0','2026-12-02 11:01:00','EN'),
(6,10,6,'notification.booking.confirmed',b'0','2026-12-03 09:01:00','EN'),
(7,1,7,'notification.booking.withdrawn',b'1','2026-12-03 10:01:00','EN'),
(8,7,8,'notification.booking.submitted',b'0','2026-12-04 08:01:00','EN'),
(9,10,9,'notification.booking.no_show',b'0','2026-12-14 12:01:00','EN'),
(10,1,10,'notification.booking.expired',b'0','2026-12-06 08:02:00','EN')
ON DUPLICATE KEY UPDATE is_read=VALUES(is_read);

-- 12) audit_log (10)
INSERT INTO audit_log (id, user_id, action, entity_type, entity_id, performed_at, details) VALUES
(1,2,'SEED_INSERT','APP_ROLE',1,'2026-01-01 08:00:00','{"note":"Seed role created"}'),
(2,2,'SEED_INSERT','APP_SETTING',1,'2026-01-01 08:00:00','{"note":"Seed setting created"}'),
(3,2,'SEED_INSERT','SERVICE',1,'2026-01-01 08:00:00','{"note":"Seed service created"}'),
(4,2,'SEED_INSERT','INSTITUTION',1,'2026-01-01 08:00:00','{"note":"Seed institution created"}'),
(5,2,'SEED_INSERT','APP_USER',1,'2026-01-01 08:00:00','{"note":"Seed user created"}'),
(6,3,'INSTITUTION_APPROVED','INSTITUTION',1,'2026-01-02 08:00:00','{"status":"APPROVED"}'),
(7,5,'BOOKING_APPROVED','BOOKING',2,'2026-12-01 10:00:00','{"bookingId":2}'),
(8,1,'BOOKING_SUBMITTED','BOOKING',1,'2026-12-01 08:00:00','{"bookingId":1}'),
(9,2,'PROVIDER_VERIFIED','PROVIDER',1,'2026-01-03 08:00:00','{"providerId":1}'),
(10,7,'BOOKING_CANCELLED','BOOKING',4,'2026-12-02 09:30:00','{"bookingId":4}')
ON DUPLICATE KEY UPDATE action=VALUES(action), details=VALUES(details);

-- 13) deletion_request (10)
INSERT INTO deletion_request (id, user_id, reason, status, requested_at, resolved_at, resolved_by) VALUES
(1,1,'No longer need account','PENDING','2026-12-01 08:00:00',NULL,NULL),
(2,7,'Privacy concern','REJECTED','2026-12-01 09:00:00','2026-12-02 09:00:00',2),
(3,10,'Duplicate account','APPROVED','2026-12-01 10:00:00','2026-12-02 10:00:00',2),
(4,1,'Testing request','REJECTED','2026-12-02 08:00:00','2026-12-03 08:00:00',2),
(5,7,'Switching email','PENDING','2026-12-02 09:00:00',NULL,NULL),
(6,10,'No reason provided','PENDING','2026-12-02 10:00:00',NULL,NULL),
(7,1,'Data cleanup','PENDING','2026-12-03 08:00:00',NULL,NULL),
(8,7,'Account closure','APPROVED','2026-12-03 09:00:00','2026-12-04 09:00:00',2),
(9,10,'Temporary request','REJECTED','2026-12-03 10:00:00','2026-12-04 10:00:00',2),
(10,1,'Final request','PENDING','2026-12-04 08:00:00',NULL,NULL)
ON DUPLICATE KEY UPDATE status=VALUES(status), resolved_at=VALUES(resolved_at);

-- 14) language_preference (10) - user_id unique
INSERT INTO language_preference (id, user_id, language_code, updated_at) VALUES
(1,1,'EN','2026-01-01 08:00:00'),
(2,2,'EN','2026-01-01 08:00:00'),
(3,3,'EN','2026-01-01 08:00:00'),
(4,4,'SW','2026-01-01 08:00:00'),
(5,5,'EN','2026-01-01 08:00:00'),
(6,6,'SW','2026-01-01 08:00:00'),
(7,7,'EN','2026-01-01 08:00:00'),
(8,8,'SW','2026-01-01 08:00:00'),
(9,9,'EN','2026-01-01 08:00:00'),
(10,10,'SW','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE language_code=VALUES(language_code), updated_at=VALUES(updated_at);

-- 15) password_reset_token (10) - reference unique
INSERT INTO password_reset_token (id, user_id, reference, token_hash, expires_at, consumed_at, attempts, created_at) VALUES
(1,1,'RESET-REF-0001','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:00:00',NULL,0,'2026-12-01 08:00:00'),
(2,2,'RESET-REF-0002','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:10:00','2026-12-01 08:30:00',1,'2026-12-01 08:10:00'),
(3,3,'RESET-REF-0003','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:20:00',NULL,0,'2026-12-01 08:20:00'),
(4,4,'RESET-REF-0004','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:30:00',NULL,2,'2026-12-01 08:30:00'),
(5,5,'RESET-REF-0005','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:40:00','2026-12-01 09:00:00',1,'2026-12-01 08:40:00'),
(6,6,'RESET-REF-0006','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:50:00',NULL,0,'2026-12-01 08:50:00'),
(7,7,'RESET-REF-0007','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 10:00:00',NULL,1,'2026-12-01 09:00:00'),
(8,8,'RESET-REF-0008','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 10:10:00',NULL,0,'2026-12-01 09:10:00'),
(9,9,'RESET-REF-0009','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 10:20:00','2026-12-01 09:50:00',1,'2026-12-01 09:20:00'),
(10,10,'RESET-REF-0010','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 10:30:00',NULL,0,'2026-12-01 09:30:00')
ON DUPLICATE KEY UPDATE attempts=VALUES(attempts), consumed_at=VALUES(consumed_at);

-- 16) verification_challenge (10)
INSERT INTO verification_challenge (id, user_id, challenge_type, channel, target_value, code_hash, expires_at, consumed_at, attempts, created_at) VALUES
(1,1,'REGISTRATION','PHONE','+255720000001','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 08:30:00','2026-12-01 08:10:00',0,'2026-12-01 08:00:00'),
(2,2,'REGISTRATION','EMAIL','admin@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 08:30:00','2026-12-01 08:11:00',0,'2026-12-01 08:00:00'),
(3,3,'CONTACT_CHANGE','PHONE','+255720000003','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 08:40:00',NULL,1,'2026-12-01 08:10:00'),
(4,4,'REGISTRATION','PHONE','+255720000004','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 08:40:00','2026-12-01 08:15:00',0,'2026-12-01 08:10:00'),
(5,5,'REGISTRATION','EMAIL','provider.inst@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 08:50:00','2026-12-01 08:20:00',0,'2026-12-01 08:20:00'),
(6,6,'CONTACT_CHANGE','EMAIL','provider.ind@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:00:00',NULL,0,'2026-12-01 08:30:00'),
(7,7,'REGISTRATION','PHONE','+255720000007','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:10:00','2026-12-01 08:40:00',0,'2026-12-01 08:40:00'),
(8,8,'REGISTRATION','EMAIL','sarah.manager@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:20:00','2026-12-01 08:50:00',0,'2026-12-01 08:50:00'),
(9,9,'CONTACT_CHANGE','PHONE','+255720000009','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:30:00',NULL,2,'2026-12-01 09:00:00'),
(10,10,'REGISTRATION','EMAIL','fatuma.seeker@demo.local','$2b$10$V6bew7tZ91CG/J2IT6uxwecXQc5RlmQAZ5nIFDDirW6omQrFMOS7m','2026-12-01 09:40:00','2026-12-01 09:10:00',0,'2026-12-01 09:10:00')
ON DUPLICATE KEY UPDATE attempts=VALUES(attempts), consumed_at=VALUES(consumed_at);

-- 17) verification_record (10)
INSERT INTO verification_record (id, provider_id, institution_id, decision, decided_by_user_id, decided_at, credential_reference, identity_details, qualifications, document_reference, created_at) VALUES
(1,1,1,'APPROVED',2,'2026-01-03 08:00:00','CRED-001','ID-PRV-001','BSc Counselling','docs/provider-1.pdf','2026-01-01 08:00:00'),
(2,2,NULL,'APPROVED',2,'2026-01-03 08:10:00','CRED-002','ID-PRV-002','MSc Psychology','docs/provider-2.pdf','2026-01-01 08:00:00'),
(3,3,2,'APPROVED',2,'2026-01-03 08:20:00','CRED-003','ID-PRV-003','BA Education','docs/provider-3.pdf','2026-01-01 08:00:00'),
(4,4,3,'APPROVED',2,'2026-01-03 08:30:00','CRED-004','ID-PRV-004','MD','docs/provider-4.pdf','2026-01-01 08:00:00'),
(5,5,5,'APPROVED',2,'2026-01-03 08:40:00','CRED-005','ID-PRV-005','BD Theology','docs/provider-5.pdf','2026-01-01 08:00:00'),
(6,6,8,'APPROVED',2,'2026-01-03 08:50:00','CRED-006','ID-PRV-006','BSc Nutrition','docs/provider-6.pdf','2026-01-01 08:00:00'),
(7,7,6,'APPROVED',2,'2026-01-03 09:00:00','CRED-007','ID-PRV-007','MEd','docs/provider-7.pdf','2026-01-01 08:00:00'),
(8,8,9,'PENDING',NULL,NULL,'CRED-008','ID-PRV-008','Diploma Counselling','docs/provider-8.pdf','2026-01-01 08:00:00'),
(9,9,10,'APPROVED',2,'2026-01-03 09:20:00','CRED-009','ID-PRV-009','MA Counselling','docs/provider-9.pdf','2026-01-01 08:00:00'),
(10,10,4,'APPROVED',2,'2026-01-03 09:30:00','CRED-010','ID-PRV-010','BA Theology','docs/provider-10.pdf','2026-01-01 08:00:00')
ON DUPLICATE KEY UPDATE decision=VALUES(decision), decided_at=VALUES(decided_at);

SET FOREIGN_KEY_CHECKS = 1;
