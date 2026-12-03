-- Create Database

CREATE DATABASE rugby_club;
USE rugby_club;

CREATE TABLE Member (
    member_id      INT AUTO_INCREMENT PRIMARY KEY,
    first_name     VARCHAR(50)  NOT NULL,
    last_name      VARCHAR(50)  NOT NULL,
    join_date      DATE         NOT NULL,
    member_status  VARCHAR(20)  NOT NULL
);

CREATE TABLE Game (
    event_id        INT AUTO_INCREMENT PRIMARY KEY,
    event_date      DATE          NOT NULL,
    location        VARCHAR(100),
    opposing_team   VARCHAR(100)  NOT NULL,
    points_for      INT,
    points_against  INT
);

CREATE TABLE Funding (
    source_id    INT AUTO_INCREMENT PRIMARY KEY,
    source_name  VARCHAR(100) NOT NULL,
    source_type  VARCHAR(50)
);

CREATE TABLE Financial_Transaction (
    transaction_id    INT AUTO_INCREMENT PRIMARY KEY,
    amount            DECIMAL(10,2) NOT NULL,
    transaction_date  DATE          NOT NULL,
    transaction_type  VARCHAR(30)   NOT NULL,
    description       VARCHAR(255)
);

CREATE TABLE Dues (
    dues_id    INT AUTO_INCREMENT PRIMARY KEY,
    member_id  INT           NOT NULL,
    season     VARCHAR(20)   NOT NULL,
    amount     DECIMAL(10,2) NOT NULL,
    due_date   DATE          NOT NULL,
    CONSTRAINT fk_dues_member
        FOREIGN KEY (member_id) REFERENCES Member (member_id)
);

CREATE TABLE Due_Payments (
    payment_id      INT AUTO_INCREMENT PRIMARY KEY,
    dues_id         INT  NOT NULL,
    transaction_id  INT  NOT NULL UNIQUE,
    payment_date    DATE NOT NULL,
    CONSTRAINT fk_duepay_dues
        FOREIGN KEY (dues_id) REFERENCES Dues (dues_id),
    CONSTRAINT fk_duepay_transaction
        FOREIGN KEY (transaction_id) REFERENCES Financial_Transaction (transaction_id)
);

CREATE TABLE Availability (
    member_id  INT NOT NULL,
    event_id   INT NOT NULL,
    PRIMARY KEY (member_id, event_id),
    CONSTRAINT fk_avail_member
        FOREIGN KEY (member_id) REFERENCES Member (member_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_avail_game
        FOREIGN KEY (event_id) REFERENCES Game (event_id)
        ON DELETE CASCADE
);

CREATE TABLE Funds (
    source_id       INT NOT NULL,
    transaction_id  INT NOT NULL,
    PRIMARY KEY (source_id, transaction_id),
    CONSTRAINT fk_funds_funding
        FOREIGN KEY (source_id) REFERENCES Funding (source_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_funds_transaction
        FOREIGN KEY (transaction_id) REFERENCES Financial_Transaction (transaction_id)
        ON DELETE CASCADE
);

CREATE TABLE Pays_For (
    transaction_id  INT NOT NULL,
    event_id        INT NOT NULL,
    PRIMARY KEY (transaction_id, event_id),
    CONSTRAINT fk_paysfor_transaction
        FOREIGN KEY (transaction_id) REFERENCES Financial_Transaction (transaction_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_paysfor_game
        FOREIGN KEY (event_id) REFERENCES Game (event_id)
        ON DELETE CASCADE
);

CREATE TABLE Player_Stats (
    event_id   INT NOT NULL,
    member_id  INT NOT NULL,
    tries      INT NOT NULL DEFAULT 0,
    tackles    INT NOT NULL DEFAULT 0,
    penalties  INT NOT NULL DEFAULT 0,
    PRIMARY KEY (event_id, member_id),
    CONSTRAINT fk_stats_game
        FOREIGN KEY (event_id) REFERENCES Game (event_id),
    CONSTRAINT fk_stats_member
        FOREIGN KEY (member_id) REFERENCES Member (member_id)
);