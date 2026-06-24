-- YangzihesobachMobile — Seed Data
-- Run this AFTER schema.sql to populate with the demo data.

-- ── App metadata ──────────────────────────────────────────────────────────────

INSERT INTO app_meta (version, "lastUpdated", "joinCode", "organizerCode")
VALUES (1, '2026-05-15T18:00:00Z', 'YANGZI26', 'BACH2026');

-- ── Guests ────────────────────────────────────────────────────────────────────

INSERT INTO guests (id, name, nickname, role, instagram, "arrivalDate", "departureDate", "isGolfer") VALUES
  ('yangzi', 'Yangzi', 'The Groom', 'groom', 'theyangziriver', '2026-05-26', '2026-05-31', true),
  ('jared',  'Jared',  NULL, 'Organizer',     'jaredsuntan',    '2026-05-26', '2026-05-31', true),
  ('albert', 'Albert', NULL, 'Golf Lead',     'albertweng13',   '2026-05-26', '2026-05-31', true),
  ('steven', 'Steven', NULL, 'Club + Dining', 'stevenchen313',  '2026-05-26', '2026-05-31', true),
  ('daniel', 'Daniel', NULL, 'Housing',       'heisdaniel',     '2026-05-26', '2026-05-31', true),
  ('sean',   'Sean',   NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('jimmy',  'Jimmy',  NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('gabe',   'Gabe',   NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('alex',   'Alex',   NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('jake',   'Jake',   NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('julian', 'Julian', NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('yc',     'YC',     NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('lenny',  'Lenny',  NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('jtau',   'JTau',   NULL, NULL, NULL, '2026-05-29', '2026-05-31', false),
  ('philip', 'Philip', NULL, NULL, NULL, '2026-05-29', '2026-05-31', false);

-- ── Venues ────────────────────────────────────────────────────────────────────

INSERT INTO venues (id, name, address, latitude, longitude, type, url, shortlisted, selected) VALUES
  ('cosmo',        'The Cosmopolitan',       '3708 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1098, -115.1728, 'hotel',       'https://www.cosmopolitanlasvegas.com', false, true),
  ('shadow_creek', 'Shadow Creek Golf Course','3 Shadow Creek Dr, North Las Vegas, NV 89081', 36.2583, -115.1536, 'golf_course', NULL, false, true),
  ('tpc_vegas',    'TPC Las Vegas',          '9851 Canyon Run Dr, Las Vegas, NV 89144',    36.1942, -115.3178, 'golf_course', NULL, false, true),
  ('wynn_golf',    'Wynn Golf Club',         '3131 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1291, -115.1664, 'golf_course', NULL, false, true),
  ('stk',          'STK Las Vegas',          '3708 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1098, -115.1728, 'restaurant',  NULL, true,  false),
  ('hakkasan',     'Hakkasan',               '3799 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1023, -115.1703, 'restaurant',  NULL, false, true),
  ('hells_kitchen', E'Hell''s Kitchen',      '3570 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1162, -115.1745, 'restaurant',  NULL, false, true),
  ('marquee',      'Marquee Dayclub',        '3708 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1098, -115.1728, 'dayclub',     NULL, false, true),
  ('xs',           'XS Nightclub',           '3131 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1291, -115.1664, 'nightclub',   NULL, false, true),
  ('catch',        'Catch Las Vegas',        '3730 Las Vegas Blvd S, Las Vegas, NV 89158', 36.1093, -115.1744, 'restaurant',  NULL, false, true),
  ('nobu',         'Nobu Las Vegas',         '3570 Las Vegas Blvd S, Las Vegas, NV 89109', 36.1162, -115.1745, 'restaurant',  NULL, true,  false),
  ('carbone',      'Carbone',                '3730 Las Vegas Blvd S, Las Vegas, NV 89158', 36.1093, -115.1744, 'restaurant',  NULL, true,  false);

-- ── Events ────────────────────────────────────────────────────────────────────

INSERT INTO events (id, title, description, date, "startTime", "endTime", "venueId", type, outfit, anchor, locked, category) VALUES
  -- Tue May 26
  ('arrival',            'Arrival & Check-In',     'Check into The Cosmopolitan. Penthouse suite.',                    '2026-05-26', '14:00', '16:00', 'cosmo',        'logistics', NULL,                              false, true,  'Housing'),
  ('welcome_dinner',     'Casual Dinner',          'Steaks and first-night toasts at STK.',                            '2026-05-26', '19:30', '22:00', 'stk',          'dinner',    'Smart casual',                    false, false, 'Food'),
  -- Wed May 27
  ('golf_shadow',        'Golf -- Shadow Creek',   'Scramble format. Limo pickup at hotel lobby.',                     '2026-05-27', '08:00', '13:00', 'shadow_creek', 'golf',      'Golf attire. Collared shirt required.', false, true, 'Golf'),
  ('pool_recovery_wed',  'Pool Recovery',          'Chill at the Cosmo pool. Hydrate.',                                '2026-05-27', '14:00', '17:00', 'cosmo',        'activity',  NULL,                              false, false, 'TBD'),
  ('dinner_hakkasan',    'Dinner at Hakkasan',     'Cantonese cuisine. Private dining room.',                          '2026-05-27', '19:00', '21:30', 'hakkasan',     'dinner',    'Business casual',                 false, false, 'Food'),
  -- Thu May 28
  ('golf_tpc',           'Golf -- TPC Las Vegas',  'Best ball format. Early tee time.',                                '2026-05-28', '07:30', '12:30', 'tpc_vegas',    'golf',      'Golf attire',                     false, true,  'Golf'),
  ('pool_thu',           'Pool Afternoon',         'Cabana reserved. Poolside service.',                               '2026-05-28', '13:30', '17:00', 'cosmo',        'activity',  NULL,                              false, false, 'TBD'),
  ('dinner_hells',       'Dinner at Hell''s Kitchen', 'Gordon Ramsay''s. Beef Wellington is mandatory.',               '2026-05-28', '19:00', '21:30', 'hells_kitchen','dinner',    'Smart casual',                    false, false, 'Food'),
  -- Fri May 29
  ('golf_wynn',          'Golf -- Wynn Golf Club', 'Skins match. The final round.',                                   '2026-05-29', '08:00', '13:00', 'wynn_golf',    'golf',      'Golf attire. Collared shirt required.', false, true, 'Golf'),
  ('free_afternoon_fri', 'Free Afternoon',         'Spa, pool, or explore the strip.',                                 '2026-05-29', '14:00', '18:00', 'cosmo',        'free',      NULL,                              false, false, 'TBD'),
  ('welcome_dinner_fri', 'Welcome Dinner',         'The main welcome dinner. Toasts and speeches.',                    '2026-05-29', '19:30', '22:00', 'catch',        'dinner',    'Dress to impress',                true,  true,  'Food'),
  -- Sat May 30
  ('brunch_sat',         'Brunch',                 'Late brunch before the big day.',                                  '2026-05-30', '11:00', '12:30', 'cosmo',        'meal',      NULL,                              false, false, 'Food'),
  ('dayclub',            'Marquee Dayclub',        'Cabana reserved. The main party.',                                 '2026-05-30', '13:00', '18:00', 'marquee',      'activity',  NULL,                              true,  true,  'Dayclub'),
  ('final_dinner',       'Final Dinner',           'Last supper. Location TBD by crew vote.',                          '2026-05-30', '20:00', '22:00', NULL,           'dinner',    'All black',                       false, false, 'Food'),
  ('club_night',         'XS Nightclub',           'VIP table. The grand finale.',                                     '2026-05-30', '22:30', '03:00', 'xs',           'activity',  'All black. No sneakers.',         true,  true,  'Club'),
  -- Sun May 31
  ('recovery_brunch',    'Recovery Brunch',        'Hair of the dog. Farewell meal.',                                  '2026-05-31', '10:00', '11:30', 'cosmo',        'meal',      NULL,                              false, false, 'Food'),
  ('checkout',           'Checkout & Departures',  'Check out by noon. Safe travels.',                                 '2026-05-31', '11:00', '14:00', 'cosmo',        'logistics', NULL,                              false, true,  'Housing');

-- ── Golf rounds ───────────────────────────────────────────────────────────────

INSERT INTO golf_rounds (id, "venueId", date, "teeTime", "playerIds", format, notes, "dressCode", pairings, checklist) VALUES
  ('round_shadow', 'shadow_creek', '2026-05-27', '08:00',
    '["yangzi","jared","albert","steven","daniel"]',
    'scramble',
    'Limo pickup at hotel lobby at 7:00 AM. Shadow Creek provides complimentary limo service.',
    'Collared shirt required. No denim. Soft spikes only.',
    '[["yangzi","jared","albert"],["steven","daniel"]]',
    '["Golf balls","Glove","Sunscreen","Water bottle","Towel","Hat / visor"]'),

  ('round_tpc', 'tpc_vegas', '2026-05-28', '07:30',
    '["yangzi","jared","albert","steven","daniel"]',
    'best_ball',
    'Driving range opens at 6:30 AM. Carts included. Course is desert-links style.',
    'Collared shirt. Golf shoes required.',
    '[["yangzi","steven","daniel"],["jared","albert"]]',
    '["Golf balls","Glove","Sunscreen","Water bottle","Towel","Hat / visor"]'),

  ('round_wynn', 'wynn_golf', '2026-05-29', '08:00',
    '["yangzi","jared","albert","steven","daniel"]',
    'skins',
    'The final round. Skins match -- bring cash for side bets. Walking distance from hotel.',
    'Collared shirt required. No cargo shorts.',
    '[["yangzi","albert","steven"],["jared","daniel"]]',
    '["Golf balls","Glove","Sunscreen","Water bottle","Towel","Hat / visor"]');

-- ── Golf tees ────────────────────────────────────────────────────────────────

INSERT INTO golf_tees (id, "venueId", color, "courseRating", slope,
  par1,par2,par3,par4,par5,par6,par7,par8,par9,par10,par11,par12,par13,par14,par15,par16,par17,par18,
  si1,si2,si3,si4,si5,si6,si7,si8,si9,si10,si11,si12,si13,si14,si15,si16,si17,si18)
VALUES
  -- Shadow Creek (Par 72)
  ('sc_championship', 'shadow_creek', 'Championship', 74.5, 145,
    4,4,4,5,3,4,5,3,4, 4,4,4,3,4,4,5,3,5,
    13,9,1,7,15,3,11,17,5, 12,18,14,8,4,2,6,16,10),
  ('sc_back', 'shadow_creek', 'Back', 73.2, 138,
    4,4,4,5,3,4,5,3,4, 4,4,4,3,4,4,5,3,5,
    13,9,1,7,15,3,11,17,5, 12,18,14,8,4,2,6,16,10),
  ('sc_white', 'shadow_creek', 'White', 72.0, 125,
    4,4,4,5,3,4,5,3,4, 4,4,4,3,4,4,5,3,5,
    13,9,1,7,15,3,11,17,5, 12,18,14,8,4,2,6,16,10),
  -- TPC Las Vegas (Par 71)
  ('tpc_gold', 'tpc_vegas', 'TPC Gold', 73.9, 146,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  ('tpc_blue', 'tpc_vegas', 'Blue', 72.3, 136,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  ('tpc_bluewhite', 'tpc_vegas', 'Blue/White', 69.6, 131,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  ('tpc_white', 'tpc_vegas', 'White', 68.3, 125,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  ('tpc_whitered', 'tpc_vegas', 'White/Red', 66.5, 116,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  ('tpc_red', 'tpc_vegas', 'Red', 63.9, 106,
    4,3,4,5,4,5,3,4,4, 4,4,3,4,4,5,3,4,4,
    17,5,1,11,15,9,7,3,13, 12,4,18,2,16,6,14,8,10),
  -- Wynn Golf Club (Par 70)
  ('wynn_black', 'wynn_golf', 'Black', 71.1, 119,
    4,3,4,4,4,3,5,4,3, 5,3,5,4,4,3,4,4,4,
    15,11,1,5,17,13,9,3,7, 4,14,18,8,10,12,16,6,2),
  ('wynn_gold', 'wynn_golf', 'Gold', 68.7, 117,
    4,3,4,4,4,3,5,4,3, 5,3,5,4,4,3,4,4,4,
    15,11,1,5,17,13,9,3,7, 4,14,18,8,10,12,16,6,2),
  ('wynn_platinum', 'wynn_golf', 'Platinum', 67.2, 113,
    4,3,4,4,4,3,5,4,3, 5,3,5,4,4,3,4,4,4,
    15,11,1,5,17,13,9,3,7, 4,14,18,8,10,12,16,6,2),
  ('wynn_bronze', 'wynn_golf', 'Bronze', 64.9, 105,
    4,3,4,4,4,3,5,4,3, 5,3,5,4,4,3,4,4,4,
    15,11,1,5,17,13,9,3,7, 4,14,18,8,10,12,16,6,2);

-- ── Decisions ─────────────────────────────────────────────────────────────────

INSERT INTO decisions (id, question, options, deadline, status, "ownerId", notes, "finalSelection") VALUES
  ('farewell_spot', 'Final dinner spot?',
    '["Catch","Nobu","Carbone"]',
    '2026-05-28', 'shortlist', 'steven',
    'Catch is where the welcome dinner is -- might want variety. Nobu and Carbone are both top tier.',
    NULL),

  ('day3_activity', 'Thursday afternoon activity?',
    '["TopGolf","Shooting range","ATV desert tour"]',
    '2026-05-26', 'open', 'jared', NULL, NULL),

  ('club_night_dress', 'Saturday night dress code?',
    '["All black","Smart casual","Theme: white party"]',
    NULL, 'locked', 'steven',
    'Locked in. All black for XS. No sneakers.',
    'All black');

-- ── Update posts ──────────────────────────────────────────────────────────────

INSERT INTO updates (id, "authorId", title, body, "timestamp", pinned, type, "bulletItems", "pollOptions", attachments, reactions, comments) VALUES
  ('welcome', 'jared',
    'YangziHeSoBach is officially on',
    'The squad is locked in. Vegas, May 26-31. Golf-first, party weekend. Let''s go.',
    '2026-04-15T10:00:00Z', true, 'text',
    '[]',
    '[]',
    '[]',
    '[{"type":"fire","userIds":["yangzi","albert","steven","daniel","sean","jimmy"]},{"type":"party","userIds":["gabe","alex","jake","julian"]}]',
    '[{"id":"c1","authorId":"yangzi","body":"LET''S RIDE","timestamp":"2026-04-15T10:05:00Z"},{"id":"c2","authorId":"albert","body":"Golf bags are packed","timestamp":"2026-04-15T10:12:00Z"},{"id":"c3","authorId":"sean","body":"Counting down the days","timestamp":"2026-04-15T11:30:00Z"}]'),

  ('hotel_confirmed', 'daniel',
    'Hotel confirmed',
    'Cosmopolitan penthouse suite booked. Two bedrooms, wraparound terrace, strip views.',
    '2026-04-20T14:30:00Z', false, 'bullet',
    '["Wraparound terrace with strip views","Two king bedrooms + living area","Pool & cabana access included","Valet parking arranged"]',
    '[]',
    '[]',
    '[{"type":"fire","userIds":["yangzi","jared","steven"]}]',
    '[{"id":"c4","authorId":"steven","body":"The terrace is going to be insane","timestamp":"2026-04-20T15:00:00Z"}]'),

  ('golf_booked', 'albert',
    'Golf is booked',
    'Three rounds locked in. Bring your A game.',
    '2026-05-01T09:00:00Z', false, 'bullet',
    '["Wed: Shadow Creek -- scramble format","Thu: TPC Las Vegas -- best ball","Fri: Wynn Golf Club -- skins match"]',
    '[]',
    '[]',
    '[{"type":"golf","userIds":["yangzi","jared","steven","daniel"]},{"type":"fire","userIds":["albert"]}]',
    '[]'),

  ('dinner_poll', 'steven',
    'Vote: Saturday final dinner',
    'Three options on the shortlist. Cast your vote.',
    '2026-05-05T16:00:00Z', false, 'poll',
    '[]',
    '[{"id":"poll_catch","label":"Catch","voterIds":["jared","albert","sean"]},{"id":"poll_nobu","label":"Nobu","voterIds":["yangzi","steven","daniel","jimmy","gabe"]},{"id":"poll_carbone","label":"Carbone","voterIds":["alex","jake","julian"]}]',
    '[]',
    '[{"type":"beer","userIds":["yangzi","steven"]}]',
    '[]'),

  ('packing_list', 'jared',
    'Packing essentials',
    'Don''t forget these. Vegas in late May is 90+ degrees.',
    '2026-05-10T11:00:00Z', false, 'bullet',
    '["Sunscreen (SPF 50+)","Golf attire -- collared shirts, no denim","All-black outfit for Saturday night","Comfortable walking shoes for the strip","Swimsuit + coverup for dayclub","Chargers / portable battery"]',
    '[]',
    '[]',
    '[{"type":"fire","userIds":["daniel"]}]',
    '[{"id":"c5","authorId":"gabe","body":"Do we need golf shoes or do they rent?","timestamp":"2026-05-10T12:00:00Z"},{"id":"c6","authorId":"albert","body":"Bring your own if you have them. Rentals available at all 3 courses.","timestamp":"2026-05-10T12:15:00Z"}]'),

  ('activity_poll', 'jared',
    'Vote: Thursday afternoon',
    'We have a free afternoon on Thursday. What do we want to do?',
    '2026-05-12T09:00:00Z', false, 'poll',
    '[]',
    '[{"id":"poll_topgolf","label":"TopGolf","voterIds":["albert","steven","daniel"]},{"id":"poll_shooting","label":"Shooting range","voterIds":["yangzi","jared","sean","jimmy"]},{"id":"poll_atv","label":"ATV desert tour","voterIds":["gabe","alex"]}]',
    '[]',
    '[]',
    '[]'),

  ('xs_details', 'steven',
    'XS Nightclub -- Saturday',
    'VIP table confirmed for 15. Dress code is all black, no sneakers. Doors at 10:30 PM.',
    '2026-05-15T18:00:00Z', false, 'text',
    '[]',
    '[]',
    '[{"id":"att1","label":"XS Dress Code","url":"https://xslasvegas.com/dress-code"}]',
    '[{"type":"party","userIds":["yangzi","jared","albert","steven","daniel","sean","jimmy","gabe"]},{"type":"fire","userIds":["alex","jake","julian"]}]',
    '[{"id":"c7","authorId":"julian","body":"This is going to be legendary","timestamp":"2026-05-15T18:30:00Z"},{"id":"c8","authorId":"jimmy","body":"Can we get bottle service?","timestamp":"2026-05-15T19:00:00Z"},{"id":"c9","authorId":"steven","body":"Already included with the table","timestamp":"2026-05-15T19:05:00Z"}]');

-- ── Housings ────────────────────────────────────────────────────────────────

INSERT INTO housings (id, "venueId", type, "checkIn", "checkOut", "confirmationNumber", notes, amenities, rooms) VALUES
  ('cosmo_suite', 'cosmo', 'hotel', '2026-05-26', '2026-05-31',
    'COSMO-8472619',
    'Penthouse suite on the 50th floor. Wraparound terrace with strip views. Contact Daniel for key pickup.',
    '["Pool access","Cabana reserved","Valet parking","Fitness center","Wraparound terrace","Strip views","Room service","Concierge","Spa access","In-room bar"]',
    '[{"id":"room_master","name":"Master Bedroom","bedType":"King","guestIds":["yangzi","jared"],"notes":"Groom gets first pick"},{"id":"room_second","name":"Second Bedroom","bedType":"King","guestIds":["albert","steven"],"notes":null},{"id":"room_living","name":"Living Area","bedType":"2 Sofa beds","guestIds":["daniel","sean","jimmy"],"notes":"Sofa beds pull out. Extra pillows in closet."},{"id":"room_overflow","name":"Adjoining Room","bedType":"2 Queens","guestIds":["gabe","alex","jake","julian"],"notes":"Connected via hallway door. Same floor."},{"id":"room_overflow_2","name":"Adjoining Room 2","bedType":"2 Queens","guestIds":["yc","lenny","jtau","philip"],"notes":"Down the hall. Same floor."}]');

-- ── RSVPs (computed: guests × events, skip pre-arrival and golf for non-golfers) ──

INSERT INTO rsvps ("userId", "eventId", status)
SELECT g.id, e.id, 'going'
FROM guests g
CROSS JOIN events e
WHERE e.date >= g."arrivalDate"
  AND NOT (g."isGolfer" = false AND e.type = 'golf');
