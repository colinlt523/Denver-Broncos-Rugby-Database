-- Populate Member Table --
INSERT INTO Member (member_id, first_name, last_name, join_date, member_status) VALUES
('0001', 'John',      'Elway',       '2023-09-01', 'Active'),
('0002', 'Terrell',   'Davis',       '2023-09-01', 'Active'),
('0003', 'Shannon',   'Sharpe',      '2023-09-08', 'Active'),
('0004', 'Steve',     'Atwater',     '2023-09-15', 'Active'),
('0005', 'Champ',     'Bailey',      '2024-01-12', 'Active'),
('0006', 'Randy',     'Gradishar',   '2024-01-12', 'Active'),
('0007', 'Floyd',     'Little',      '2024-02-03', 'Active'),
('0008', 'Gary',      'Zimmerman',   '2024-09-02', 'Active'),
('0009', 'Von',       'Miller',      '2024-09-02', 'Active'),
('0010', 'Bo',        'Nix',         '2024-09-09', 'Active'),
('0011', 'Karl',      'Mecklenburg', '2025-01-10', 'Active'),
('0012', 'Demaryius', 'Thomas',      '2025-01-10', 'Inactive'),
('0013', 'Tom',       'Jackson',     '2025-09-01', 'Active'),
('0014', 'Peyton',    'Manning',     '2025-09-01', 'Active'),
('0015', 'Emmanuel',  'Sanders',     '2025-09-08', 'Inactive'),
('0016', 'Jason',     'Elam',        '2025-09-15', 'Active'),
('0017', 'Rod',       'Smith',       '2026-01-09', 'Active'),
('0018', 'Ed',        'McCaffery',   '2026-01-09', 'Active'),
('0019', 'Aqib',      'Talib',       '2026-01-16', 'Active'),
('0020', 'Nik',       'Bonitto',     '2026-01-23', 'Active');

-- Populate Gamer Table --
INSERT INTO Game (Event_ID, event_date, location, Opposing_Team, Points_for, Points_against) VALUES
('0001', '2026-09-12', 'Home Field',               'Mt. Saint Mary', 24, 17),
('0002', '2026-09-26', 'Loyola Maryland Campus',   'Loyola Maryland',   12, 19),
('0003', '2026-10-03', 'Home Field',               'UMBC',              31, 10),
('0004', '2026-10-17', 'George Mason Campus',      'George Mason',      20, 20),
('0005', '2026-10-31', 'Home Field',               'Forstburg State',   27, 14),
('0006', '2026-11-14', 'Georgetown Campus',        'Georgetown',        15, 22),
('0007', '2026-11-21', 'Home Field',               'JMU',               33, 8);

-- Populate Funding Table --
INSERT INTO Funding (Source_id, Source_name, Source_type) VALUES
(1, 'Member Dues',          'Membership'),
(2, 'Local Sports Shop',    'Sponsor'),
(3, 'Spring Car Wash',      'Fundraiser'),
(4, 'Alumni Association',   'Donation');

-- Populate Financial Transaction --
INSERT INTO Financial_Transaction (Transaction_id, amount, Transaction_Date, Transaction_type, Description) VALUES
(1,  150.00,  '2026-09-01', 'Income',  'Fall 2026 dues - John Elway'),
(2,  150.00,  '2026-09-01', 'Income',  'Fall 2026 dues - Terrell Davis'),
(3,  150.00,  '2026-09-02', 'Income',  'Fall 2026 dues - Shannon Sharpe'),
(4,  150.00,  '2026-09-03', 'Income',  'Fall 2026 dues - Steve Atwater'),
(5,  150.00,  '2026-09-04', 'Income',  'Fall 2026 dues - Champ Bailey'),
(6,  150.00,  '2026-09-05', 'Income',  'Fall 2026 dues - Randy Gradishar'),
(7,  150.00,  '2026-09-06', 'Income',  'Fall 2026 dues - Floyd Little'),
(8,  150.00,  '2026-09-08', 'Income',  'Fall 2026 dues - Gary Zimmerman'),
(9,  150.00,  '2026-09-08', 'Income',  'Fall 2026 dues - Von Miller'),
(10, 150.00,  '2026-09-09', 'Income',  'Fall 2026 dues - Bo Nix'),
(11, 150.00,  '2026-09-10', 'Income',  'Fall 2026 dues - Karl Mecklenburg'),
(12, 150.00,  '2026-09-11', 'Income',  'Fall 2026 dues - Tom Jackson'),
(13, 150.00,  '2026-09-12', 'Income',  'Fall 2026 dues - Peyton Manning'),
(14, 150.00,  '2026-09-13', 'Income',  'Fall 2026 dues - Rod Smith'),
(15, 150.00,  '2026-09-14', 'Income',  'Fall 2026 dues - Ed McCaffery'),
(16, 1000.00, '2026-09-05', 'Income',  'Local Sports Shop sponsorship'),
(17, 120.00,  '2026-09-12', 'Expense', 'Referee fee - Mt. Saint Mary game'),
(18, 250.00,  '2026-09-26', 'Expense', 'Bus rental - Loyola Maryland away game'),
(19, 120.00,  '2026-10-03', 'Expense', 'Referee fee - UMBC game'),
(20, 300.00,  '2026-10-17', 'Expense', 'Bus rental - George Mason away game'),
(21, 400.00,  '2026-10-31', 'Expense', 'Field rental and equipment - Forstburg State game'),
(22, 500.00,  '2026-11-01', 'Income',  'Alumni Association donation');