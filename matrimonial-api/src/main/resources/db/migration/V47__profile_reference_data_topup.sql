-- Tops up the starter reference lists (religion, community, mother tongue, education, profession, gothram, nakshatra, country,
-- state, city) one VALUE at a time. V46 seeded a list only while the whole list was empty, so a list where Ops had already
-- entered even a single value (for example one mother tongue) never received the starter values and the drop-downs showed
-- almost nothing. This adds every starter value that is missing (compared ignoring case, and under the same parent for a
-- state or city); values Ops entered, changed or switched off are never touched, and new values are appended after the
-- existing order. Safe to run again: it adds nothing once every starter value exists.

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'RELIGION', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'RELIGION'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Hindu' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Muslim' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Christian' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Sikh' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Jain' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Buddhist' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Parsi' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Jewish' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'No religion' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 10 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'RELIGION' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'COMMUNITY', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'COMMUNITY'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Brahmin' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Iyer' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Iyengar' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Kshatriya' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Rajput' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Vaishya' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Agarwal' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Bania' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Maratha' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Reddy' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Naidu' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Kamma' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Kapu' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Velama' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Yadav' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Nair' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Ezhava' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Lingayat' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Vokkaliga' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Gounder' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Mudaliar' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Chettiar' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Nadar' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Thevar' AS value, NULL AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Vanniyar' AS value, NULL AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Jat' AS value, NULL AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Khatri' AS value, NULL AS parent_value, 27 AS display_order
UNION ALL
  SELECT 'Kayastha' AS value, NULL AS parent_value, 28 AS display_order
UNION ALL
  SELECT 'Patel' AS value, NULL AS parent_value, 29 AS display_order
UNION ALL
  SELECT 'Gupta' AS value, NULL AS parent_value, 30 AS display_order
UNION ALL
  SELECT 'Sunni' AS value, NULL AS parent_value, 31 AS display_order
UNION ALL
  SELECT 'Shia' AS value, NULL AS parent_value, 32 AS display_order
UNION ALL
  SELECT 'Syed' AS value, NULL AS parent_value, 33 AS display_order
UNION ALL
  SELECT 'Pathan' AS value, NULL AS parent_value, 34 AS display_order
UNION ALL
  SELECT 'Sheikh' AS value, NULL AS parent_value, 35 AS display_order
UNION ALL
  SELECT 'Catholic' AS value, NULL AS parent_value, 36 AS display_order
UNION ALL
  SELECT 'Protestant' AS value, NULL AS parent_value, 37 AS display_order
UNION ALL
  SELECT 'Syrian Christian' AS value, NULL AS parent_value, 38 AS display_order
UNION ALL
  SELECT 'Jain - Digambar' AS value, NULL AS parent_value, 39 AS display_order
UNION ALL
  SELECT 'Jain - Shwetambar' AS value, NULL AS parent_value, 40 AS display_order
UNION ALL
  SELECT 'Sikh - Jat' AS value, NULL AS parent_value, 41 AS display_order
UNION ALL
  SELECT 'Sikh - Khatri' AS value, NULL AS parent_value, 42 AS display_order
UNION ALL
  SELECT 'Scheduled Caste' AS value, NULL AS parent_value, 43 AS display_order
UNION ALL
  SELECT 'Scheduled Tribe' AS value, NULL AS parent_value, 44 AS display_order
UNION ALL
  SELECT 'Other Backward Class' AS value, NULL AS parent_value, 45 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 46 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'COMMUNITY' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'MOTHER_TONGUE', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'MOTHER_TONGUE'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Telugu' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Tamil' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Kannada' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Malayalam' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Hindi' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Marathi' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Gujarati' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Bengali' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Odia' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Punjabi' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Urdu' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Assamese' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Konkani' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Tulu' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Kashmiri' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Sindhi' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Nepali' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Manipuri' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Maithili' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Bhojpuri' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Rajasthani' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Sanskrit' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'English' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 24 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'MOTHER_TONGUE' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'EDUCATION', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'EDUCATION'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Below 10th' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT '10th / SSC' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT '12th / Intermediate' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Diploma' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'ITI' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Engineering (B.E / B.Tech)' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Science (B.Sc)' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Commerce (B.Com)' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Arts (B.A)' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Computer (BCA)' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Medicine (MBBS)' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Pharmacy' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Law (LLB)' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Bachelor''s - Other' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Master''s - Engineering (M.E / M.Tech)' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Master''s - Science (M.Sc)' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Master''s - Business (MBA / PGDM)' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Master''s - Computer (MCA)' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Master''s - Commerce (M.Com)' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Master''s - Arts (M.A)' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Master''s - Medicine (MD / MS)' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Chartered Accountant (CA)' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Company Secretary (CS)' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Doctorate (Ph.D)' AS value, NULL AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 25 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'EDUCATION' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'PROFESSION', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'PROFESSION'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Software Professional' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'IT / Technology - Other' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Engineer - Non IT' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Doctor' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Nurse / Healthcare' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Pharmacist' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Teacher / Professor' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Government Employee' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Banking / Finance' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Chartered Accountant' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Lawyer' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Business Owner' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Self Employed' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Farmer / Agriculture' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Manager / Executive' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Sales / Marketing' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Architect / Designer' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Civil Services' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Defence / Armed Forces' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Police / Security' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Merchant Navy / Aviation' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Media / Journalism' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Artist / Performer' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Hospitality / Tourism' AS value, NULL AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Student' AS value, NULL AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Homemaker' AS value, NULL AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Not working' AS value, NULL AS parent_value, 27 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 28 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'PROFESSION' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'GOTHRAM', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'GOTHRAM'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Bharadwaja' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Kashyapa' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Vasishta' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Vishwamitra' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Gautama' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Atri' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Jamadagni' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Agastya' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Angirasa' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Shandilya' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Kaundinya' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Kaushika' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Harita' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Srivatsa' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Vatsa' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Atreya' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Garga' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Mudgala' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Parasara' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Sankriti' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Upamanyu' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Vadhula' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Vishnu Vriddhi' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 24 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'GOTHRAM' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'NAKSHATRA', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'NAKSHATRA'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Ashwini' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Bharani' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Krittika' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Rohini' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Mrigashira' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Ardra' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Punarvasu' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Pushya' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Ashlesha' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Magha' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Purva Phalguni' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Uttara Phalguni' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Hasta' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Chitra' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Swati' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Vishakha' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Anuradha' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Jyeshtha' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Mula' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Purva Ashadha' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Uttara Ashadha' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Shravana' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Dhanishta' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Shatabhisha' AS value, NULL AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Purva Bhadrapada' AS value, NULL AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Uttara Bhadrapada' AS value, NULL AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Revati' AS value, NULL AS parent_value, 27 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'NAKSHATRA' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'COUNTRY', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'COUNTRY'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'India' AS value, NULL AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'United States' AS value, NULL AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'United Kingdom' AS value, NULL AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Canada' AS value, NULL AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Australia' AS value, NULL AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'New Zealand' AS value, NULL AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'United Arab Emirates' AS value, NULL AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Saudi Arabia' AS value, NULL AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Qatar' AS value, NULL AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Kuwait' AS value, NULL AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Oman' AS value, NULL AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Bahrain' AS value, NULL AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Singapore' AS value, NULL AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Malaysia' AS value, NULL AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Germany' AS value, NULL AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'France' AS value, NULL AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Netherlands' AS value, NULL AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Ireland' AS value, NULL AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Italy' AS value, NULL AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Switzerland' AS value, NULL AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Sweden' AS value, NULL AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Japan' AS value, NULL AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'South Africa' AS value, NULL AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Sri Lanka' AS value, NULL AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Nepal' AS value, NULL AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Bangladesh' AS value, NULL AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Other' AS value, NULL AS parent_value, 27 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'COUNTRY' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'STATE', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'STATE'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Andhra Pradesh' AS value, 'India' AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Arunachal Pradesh' AS value, 'India' AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Assam' AS value, 'India' AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Bihar' AS value, 'India' AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Chhattisgarh' AS value, 'India' AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Goa' AS value, 'India' AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Gujarat' AS value, 'India' AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Haryana' AS value, 'India' AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Himachal Pradesh' AS value, 'India' AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Jharkhand' AS value, 'India' AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Karnataka' AS value, 'India' AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Kerala' AS value, 'India' AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Madhya Pradesh' AS value, 'India' AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Maharashtra' AS value, 'India' AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Manipur' AS value, 'India' AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Meghalaya' AS value, 'India' AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Mizoram' AS value, 'India' AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Nagaland' AS value, 'India' AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Odisha' AS value, 'India' AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Punjab' AS value, 'India' AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Rajasthan' AS value, 'India' AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Sikkim' AS value, 'India' AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Tamil Nadu' AS value, 'India' AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Telangana' AS value, 'India' AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Tripura' AS value, 'India' AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Uttar Pradesh' AS value, 'India' AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Uttarakhand' AS value, 'India' AS parent_value, 27 AS display_order
UNION ALL
  SELECT 'West Bengal' AS value, 'India' AS parent_value, 28 AS display_order
UNION ALL
  SELECT 'Andaman and Nicobar Islands' AS value, 'India' AS parent_value, 29 AS display_order
UNION ALL
  SELECT 'Chandigarh' AS value, 'India' AS parent_value, 30 AS display_order
UNION ALL
  SELECT 'Dadra and Nagar Haveli and Daman and Diu' AS value, 'India' AS parent_value, 31 AS display_order
UNION ALL
  SELECT 'Delhi' AS value, 'India' AS parent_value, 32 AS display_order
UNION ALL
  SELECT 'Jammu and Kashmir' AS value, 'India' AS parent_value, 33 AS display_order
UNION ALL
  SELECT 'Ladakh' AS value, 'India' AS parent_value, 34 AS display_order
UNION ALL
  SELECT 'Lakshadweep' AS value, 'India' AS parent_value, 35 AS display_order
UNION ALL
  SELECT 'Puducherry' AS value, 'India' AS parent_value, 36 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'STATE' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));

INSERT INTO platform_config_options (id, category, value, parent_value, active, display_order, created_at, updated_at)
SELECT UUID(), 'CITY', v.value, v.parent_value, b'1', v.display_order + COALESCE((SELECT MAX(m.display_order) FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) m WHERE m.category = 'CITY'), 0), NOW(6), NOW(6)
FROM (
  SELECT 'Visakhapatnam' AS value, 'Andhra Pradesh' AS parent_value, 1 AS display_order
UNION ALL
  SELECT 'Vijayawada' AS value, 'Andhra Pradesh' AS parent_value, 2 AS display_order
UNION ALL
  SELECT 'Guntur' AS value, 'Andhra Pradesh' AS parent_value, 3 AS display_order
UNION ALL
  SELECT 'Tirupati' AS value, 'Andhra Pradesh' AS parent_value, 4 AS display_order
UNION ALL
  SELECT 'Nellore' AS value, 'Andhra Pradesh' AS parent_value, 5 AS display_order
UNION ALL
  SELECT 'Kurnool' AS value, 'Andhra Pradesh' AS parent_value, 6 AS display_order
UNION ALL
  SELECT 'Rajahmundry' AS value, 'Andhra Pradesh' AS parent_value, 7 AS display_order
UNION ALL
  SELECT 'Kakinada' AS value, 'Andhra Pradesh' AS parent_value, 8 AS display_order
UNION ALL
  SELECT 'Kadapa' AS value, 'Andhra Pradesh' AS parent_value, 9 AS display_order
UNION ALL
  SELECT 'Anantapur' AS value, 'Andhra Pradesh' AS parent_value, 10 AS display_order
UNION ALL
  SELECT 'Eluru' AS value, 'Andhra Pradesh' AS parent_value, 11 AS display_order
UNION ALL
  SELECT 'Ongole' AS value, 'Andhra Pradesh' AS parent_value, 12 AS display_order
UNION ALL
  SELECT 'Itanagar' AS value, 'Arunachal Pradesh' AS parent_value, 13 AS display_order
UNION ALL
  SELECT 'Guwahati' AS value, 'Assam' AS parent_value, 14 AS display_order
UNION ALL
  SELECT 'Silchar' AS value, 'Assam' AS parent_value, 15 AS display_order
UNION ALL
  SELECT 'Dibrugarh' AS value, 'Assam' AS parent_value, 16 AS display_order
UNION ALL
  SELECT 'Jorhat' AS value, 'Assam' AS parent_value, 17 AS display_order
UNION ALL
  SELECT 'Patna' AS value, 'Bihar' AS parent_value, 18 AS display_order
UNION ALL
  SELECT 'Gaya' AS value, 'Bihar' AS parent_value, 19 AS display_order
UNION ALL
  SELECT 'Bhagalpur' AS value, 'Bihar' AS parent_value, 20 AS display_order
UNION ALL
  SELECT 'Muzaffarpur' AS value, 'Bihar' AS parent_value, 21 AS display_order
UNION ALL
  SELECT 'Darbhanga' AS value, 'Bihar' AS parent_value, 22 AS display_order
UNION ALL
  SELECT 'Raipur' AS value, 'Chhattisgarh' AS parent_value, 23 AS display_order
UNION ALL
  SELECT 'Bhilai' AS value, 'Chhattisgarh' AS parent_value, 24 AS display_order
UNION ALL
  SELECT 'Bilaspur' AS value, 'Chhattisgarh' AS parent_value, 25 AS display_order
UNION ALL
  SELECT 'Korba' AS value, 'Chhattisgarh' AS parent_value, 26 AS display_order
UNION ALL
  SELECT 'Panaji' AS value, 'Goa' AS parent_value, 27 AS display_order
UNION ALL
  SELECT 'Margao' AS value, 'Goa' AS parent_value, 28 AS display_order
UNION ALL
  SELECT 'Vasco da Gama' AS value, 'Goa' AS parent_value, 29 AS display_order
UNION ALL
  SELECT 'Ahmedabad' AS value, 'Gujarat' AS parent_value, 30 AS display_order
UNION ALL
  SELECT 'Surat' AS value, 'Gujarat' AS parent_value, 31 AS display_order
UNION ALL
  SELECT 'Vadodara' AS value, 'Gujarat' AS parent_value, 32 AS display_order
UNION ALL
  SELECT 'Rajkot' AS value, 'Gujarat' AS parent_value, 33 AS display_order
UNION ALL
  SELECT 'Gandhinagar' AS value, 'Gujarat' AS parent_value, 34 AS display_order
UNION ALL
  SELECT 'Bhavnagar' AS value, 'Gujarat' AS parent_value, 35 AS display_order
UNION ALL
  SELECT 'Jamnagar' AS value, 'Gujarat' AS parent_value, 36 AS display_order
UNION ALL
  SELECT 'Gurugram' AS value, 'Haryana' AS parent_value, 37 AS display_order
UNION ALL
  SELECT 'Faridabad' AS value, 'Haryana' AS parent_value, 38 AS display_order
UNION ALL
  SELECT 'Panipat' AS value, 'Haryana' AS parent_value, 39 AS display_order
UNION ALL
  SELECT 'Ambala' AS value, 'Haryana' AS parent_value, 40 AS display_order
UNION ALL
  SELECT 'Hisar' AS value, 'Haryana' AS parent_value, 41 AS display_order
UNION ALL
  SELECT 'Karnal' AS value, 'Haryana' AS parent_value, 42 AS display_order
UNION ALL
  SELECT 'Shimla' AS value, 'Himachal Pradesh' AS parent_value, 43 AS display_order
UNION ALL
  SELECT 'Dharamshala' AS value, 'Himachal Pradesh' AS parent_value, 44 AS display_order
UNION ALL
  SELECT 'Solan' AS value, 'Himachal Pradesh' AS parent_value, 45 AS display_order
UNION ALL
  SELECT 'Mandi' AS value, 'Himachal Pradesh' AS parent_value, 46 AS display_order
UNION ALL
  SELECT 'Ranchi' AS value, 'Jharkhand' AS parent_value, 47 AS display_order
UNION ALL
  SELECT 'Jamshedpur' AS value, 'Jharkhand' AS parent_value, 48 AS display_order
UNION ALL
  SELECT 'Dhanbad' AS value, 'Jharkhand' AS parent_value, 49 AS display_order
UNION ALL
  SELECT 'Bokaro' AS value, 'Jharkhand' AS parent_value, 50 AS display_order
UNION ALL
  SELECT 'Bengaluru' AS value, 'Karnataka' AS parent_value, 51 AS display_order
UNION ALL
  SELECT 'Mysuru' AS value, 'Karnataka' AS parent_value, 52 AS display_order
UNION ALL
  SELECT 'Mangaluru' AS value, 'Karnataka' AS parent_value, 53 AS display_order
UNION ALL
  SELECT 'Hubballi' AS value, 'Karnataka' AS parent_value, 54 AS display_order
UNION ALL
  SELECT 'Belagavi' AS value, 'Karnataka' AS parent_value, 55 AS display_order
UNION ALL
  SELECT 'Kalaburagi' AS value, 'Karnataka' AS parent_value, 56 AS display_order
UNION ALL
  SELECT 'Davanagere' AS value, 'Karnataka' AS parent_value, 57 AS display_order
UNION ALL
  SELECT 'Ballari' AS value, 'Karnataka' AS parent_value, 58 AS display_order
UNION ALL
  SELECT 'Shivamogga' AS value, 'Karnataka' AS parent_value, 59 AS display_order
UNION ALL
  SELECT 'Tumakuru' AS value, 'Karnataka' AS parent_value, 60 AS display_order
UNION ALL
  SELECT 'Udupi' AS value, 'Karnataka' AS parent_value, 61 AS display_order
UNION ALL
  SELECT 'Thiruvananthapuram' AS value, 'Kerala' AS parent_value, 62 AS display_order
UNION ALL
  SELECT 'Kochi' AS value, 'Kerala' AS parent_value, 63 AS display_order
UNION ALL
  SELECT 'Kozhikode' AS value, 'Kerala' AS parent_value, 64 AS display_order
UNION ALL
  SELECT 'Thrissur' AS value, 'Kerala' AS parent_value, 65 AS display_order
UNION ALL
  SELECT 'Kollam' AS value, 'Kerala' AS parent_value, 66 AS display_order
UNION ALL
  SELECT 'Kannur' AS value, 'Kerala' AS parent_value, 67 AS display_order
UNION ALL
  SELECT 'Alappuzha' AS value, 'Kerala' AS parent_value, 68 AS display_order
UNION ALL
  SELECT 'Palakkad' AS value, 'Kerala' AS parent_value, 69 AS display_order
UNION ALL
  SELECT 'Kottayam' AS value, 'Kerala' AS parent_value, 70 AS display_order
UNION ALL
  SELECT 'Malappuram' AS value, 'Kerala' AS parent_value, 71 AS display_order
UNION ALL
  SELECT 'Bhopal' AS value, 'Madhya Pradesh' AS parent_value, 72 AS display_order
UNION ALL
  SELECT 'Indore' AS value, 'Madhya Pradesh' AS parent_value, 73 AS display_order
UNION ALL
  SELECT 'Gwalior' AS value, 'Madhya Pradesh' AS parent_value, 74 AS display_order
UNION ALL
  SELECT 'Jabalpur' AS value, 'Madhya Pradesh' AS parent_value, 75 AS display_order
UNION ALL
  SELECT 'Ujjain' AS value, 'Madhya Pradesh' AS parent_value, 76 AS display_order
UNION ALL
  SELECT 'Sagar' AS value, 'Madhya Pradesh' AS parent_value, 77 AS display_order
UNION ALL
  SELECT 'Mumbai' AS value, 'Maharashtra' AS parent_value, 78 AS display_order
UNION ALL
  SELECT 'Pune' AS value, 'Maharashtra' AS parent_value, 79 AS display_order
UNION ALL
  SELECT 'Nagpur' AS value, 'Maharashtra' AS parent_value, 80 AS display_order
UNION ALL
  SELECT 'Nashik' AS value, 'Maharashtra' AS parent_value, 81 AS display_order
UNION ALL
  SELECT 'Thane' AS value, 'Maharashtra' AS parent_value, 82 AS display_order
UNION ALL
  SELECT 'Aurangabad' AS value, 'Maharashtra' AS parent_value, 83 AS display_order
UNION ALL
  SELECT 'Solapur' AS value, 'Maharashtra' AS parent_value, 84 AS display_order
UNION ALL
  SELECT 'Kolhapur' AS value, 'Maharashtra' AS parent_value, 85 AS display_order
UNION ALL
  SELECT 'Navi Mumbai' AS value, 'Maharashtra' AS parent_value, 86 AS display_order
UNION ALL
  SELECT 'Amravati' AS value, 'Maharashtra' AS parent_value, 87 AS display_order
UNION ALL
  SELECT 'Nanded' AS value, 'Maharashtra' AS parent_value, 88 AS display_order
UNION ALL
  SELECT 'Imphal' AS value, 'Manipur' AS parent_value, 89 AS display_order
UNION ALL
  SELECT 'Shillong' AS value, 'Meghalaya' AS parent_value, 90 AS display_order
UNION ALL
  SELECT 'Aizawl' AS value, 'Mizoram' AS parent_value, 91 AS display_order
UNION ALL
  SELECT 'Kohima' AS value, 'Nagaland' AS parent_value, 92 AS display_order
UNION ALL
  SELECT 'Dimapur' AS value, 'Nagaland' AS parent_value, 93 AS display_order
UNION ALL
  SELECT 'Bhubaneswar' AS value, 'Odisha' AS parent_value, 94 AS display_order
UNION ALL
  SELECT 'Cuttack' AS value, 'Odisha' AS parent_value, 95 AS display_order
UNION ALL
  SELECT 'Rourkela' AS value, 'Odisha' AS parent_value, 96 AS display_order
UNION ALL
  SELECT 'Berhampur' AS value, 'Odisha' AS parent_value, 97 AS display_order
UNION ALL
  SELECT 'Sambalpur' AS value, 'Odisha' AS parent_value, 98 AS display_order
UNION ALL
  SELECT 'Puri' AS value, 'Odisha' AS parent_value, 99 AS display_order
UNION ALL
  SELECT 'Ludhiana' AS value, 'Punjab' AS parent_value, 100 AS display_order
UNION ALL
  SELECT 'Amritsar' AS value, 'Punjab' AS parent_value, 101 AS display_order
UNION ALL
  SELECT 'Jalandhar' AS value, 'Punjab' AS parent_value, 102 AS display_order
UNION ALL
  SELECT 'Patiala' AS value, 'Punjab' AS parent_value, 103 AS display_order
UNION ALL
  SELECT 'Bathinda' AS value, 'Punjab' AS parent_value, 104 AS display_order
UNION ALL
  SELECT 'Mohali' AS value, 'Punjab' AS parent_value, 105 AS display_order
UNION ALL
  SELECT 'Jaipur' AS value, 'Rajasthan' AS parent_value, 106 AS display_order
UNION ALL
  SELECT 'Jodhpur' AS value, 'Rajasthan' AS parent_value, 107 AS display_order
UNION ALL
  SELECT 'Udaipur' AS value, 'Rajasthan' AS parent_value, 108 AS display_order
UNION ALL
  SELECT 'Kota' AS value, 'Rajasthan' AS parent_value, 109 AS display_order
UNION ALL
  SELECT 'Ajmer' AS value, 'Rajasthan' AS parent_value, 110 AS display_order
UNION ALL
  SELECT 'Bikaner' AS value, 'Rajasthan' AS parent_value, 111 AS display_order
UNION ALL
  SELECT 'Alwar' AS value, 'Rajasthan' AS parent_value, 112 AS display_order
UNION ALL
  SELECT 'Gangtok' AS value, 'Sikkim' AS parent_value, 113 AS display_order
UNION ALL
  SELECT 'Chennai' AS value, 'Tamil Nadu' AS parent_value, 114 AS display_order
UNION ALL
  SELECT 'Coimbatore' AS value, 'Tamil Nadu' AS parent_value, 115 AS display_order
UNION ALL
  SELECT 'Madurai' AS value, 'Tamil Nadu' AS parent_value, 116 AS display_order
UNION ALL
  SELECT 'Tiruchirappalli' AS value, 'Tamil Nadu' AS parent_value, 117 AS display_order
UNION ALL
  SELECT 'Salem' AS value, 'Tamil Nadu' AS parent_value, 118 AS display_order
UNION ALL
  SELECT 'Tirunelveli' AS value, 'Tamil Nadu' AS parent_value, 119 AS display_order
UNION ALL
  SELECT 'Erode' AS value, 'Tamil Nadu' AS parent_value, 120 AS display_order
UNION ALL
  SELECT 'Vellore' AS value, 'Tamil Nadu' AS parent_value, 121 AS display_order
UNION ALL
  SELECT 'Thoothukudi' AS value, 'Tamil Nadu' AS parent_value, 122 AS display_order
UNION ALL
  SELECT 'Tiruppur' AS value, 'Tamil Nadu' AS parent_value, 123 AS display_order
UNION ALL
  SELECT 'Thanjavur' AS value, 'Tamil Nadu' AS parent_value, 124 AS display_order
UNION ALL
  SELECT 'Hosur' AS value, 'Tamil Nadu' AS parent_value, 125 AS display_order
UNION ALL
  SELECT 'Hyderabad' AS value, 'Telangana' AS parent_value, 126 AS display_order
UNION ALL
  SELECT 'Warangal' AS value, 'Telangana' AS parent_value, 127 AS display_order
UNION ALL
  SELECT 'Nizamabad' AS value, 'Telangana' AS parent_value, 128 AS display_order
UNION ALL
  SELECT 'Karimnagar' AS value, 'Telangana' AS parent_value, 129 AS display_order
UNION ALL
  SELECT 'Khammam' AS value, 'Telangana' AS parent_value, 130 AS display_order
UNION ALL
  SELECT 'Secunderabad' AS value, 'Telangana' AS parent_value, 131 AS display_order
UNION ALL
  SELECT 'Mahabubnagar' AS value, 'Telangana' AS parent_value, 132 AS display_order
UNION ALL
  SELECT 'Nalgonda' AS value, 'Telangana' AS parent_value, 133 AS display_order
UNION ALL
  SELECT 'Adilabad' AS value, 'Telangana' AS parent_value, 134 AS display_order
UNION ALL
  SELECT 'Agartala' AS value, 'Tripura' AS parent_value, 135 AS display_order
UNION ALL
  SELECT 'Lucknow' AS value, 'Uttar Pradesh' AS parent_value, 136 AS display_order
UNION ALL
  SELECT 'Kanpur' AS value, 'Uttar Pradesh' AS parent_value, 137 AS display_order
UNION ALL
  SELECT 'Noida' AS value, 'Uttar Pradesh' AS parent_value, 138 AS display_order
UNION ALL
  SELECT 'Ghaziabad' AS value, 'Uttar Pradesh' AS parent_value, 139 AS display_order
UNION ALL
  SELECT 'Agra' AS value, 'Uttar Pradesh' AS parent_value, 140 AS display_order
UNION ALL
  SELECT 'Varanasi' AS value, 'Uttar Pradesh' AS parent_value, 141 AS display_order
UNION ALL
  SELECT 'Prayagraj' AS value, 'Uttar Pradesh' AS parent_value, 142 AS display_order
UNION ALL
  SELECT 'Meerut' AS value, 'Uttar Pradesh' AS parent_value, 143 AS display_order
UNION ALL
  SELECT 'Bareilly' AS value, 'Uttar Pradesh' AS parent_value, 144 AS display_order
UNION ALL
  SELECT 'Aligarh' AS value, 'Uttar Pradesh' AS parent_value, 145 AS display_order
UNION ALL
  SELECT 'Gorakhpur' AS value, 'Uttar Pradesh' AS parent_value, 146 AS display_order
UNION ALL
  SELECT 'Dehradun' AS value, 'Uttarakhand' AS parent_value, 147 AS display_order
UNION ALL
  SELECT 'Haridwar' AS value, 'Uttarakhand' AS parent_value, 148 AS display_order
UNION ALL
  SELECT 'Roorkee' AS value, 'Uttarakhand' AS parent_value, 149 AS display_order
UNION ALL
  SELECT 'Haldwani' AS value, 'Uttarakhand' AS parent_value, 150 AS display_order
UNION ALL
  SELECT 'Kolkata' AS value, 'West Bengal' AS parent_value, 151 AS display_order
UNION ALL
  SELECT 'Howrah' AS value, 'West Bengal' AS parent_value, 152 AS display_order
UNION ALL
  SELECT 'Durgapur' AS value, 'West Bengal' AS parent_value, 153 AS display_order
UNION ALL
  SELECT 'Asansol' AS value, 'West Bengal' AS parent_value, 154 AS display_order
UNION ALL
  SELECT 'Siliguri' AS value, 'West Bengal' AS parent_value, 155 AS display_order
UNION ALL
  SELECT 'Kharagpur' AS value, 'West Bengal' AS parent_value, 156 AS display_order
UNION ALL
  SELECT 'Port Blair' AS value, 'Andaman and Nicobar Islands' AS parent_value, 157 AS display_order
UNION ALL
  SELECT 'Chandigarh' AS value, 'Chandigarh' AS parent_value, 158 AS display_order
UNION ALL
  SELECT 'Daman' AS value, 'Dadra and Nagar Haveli and Daman and Diu' AS parent_value, 159 AS display_order
UNION ALL
  SELECT 'Silvassa' AS value, 'Dadra and Nagar Haveli and Daman and Diu' AS parent_value, 160 AS display_order
UNION ALL
  SELECT 'New Delhi' AS value, 'Delhi' AS parent_value, 161 AS display_order
UNION ALL
  SELECT 'Delhi' AS value, 'Delhi' AS parent_value, 162 AS display_order
UNION ALL
  SELECT 'Srinagar' AS value, 'Jammu and Kashmir' AS parent_value, 163 AS display_order
UNION ALL
  SELECT 'Jammu' AS value, 'Jammu and Kashmir' AS parent_value, 164 AS display_order
UNION ALL
  SELECT 'Leh' AS value, 'Ladakh' AS parent_value, 165 AS display_order
UNION ALL
  SELECT 'Kavaratti' AS value, 'Lakshadweep' AS parent_value, 166 AS display_order
UNION ALL
  SELECT 'Puducherry' AS value, 'Puducherry' AS parent_value, 167 AS display_order
UNION ALL
  SELECT 'Karaikal' AS value, 'Puducherry' AS parent_value, 168 AS display_order
) AS v
WHERE NOT EXISTS (SELECT 1 FROM (SELECT category, value, parent_value, display_order FROM platform_config_options) o WHERE o.category = 'CITY' AND LOWER(o.value) = LOWER(v.value) AND COALESCE(o.parent_value, '') = COALESCE(v.parent_value, ''));
