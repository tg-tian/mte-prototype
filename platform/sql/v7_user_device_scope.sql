-- No row: inherit the user's models. An empty array explicitly hides all devices.
CREATE TABLE IF NOT EXISTS user_device_scope (
    user_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL PRIMARY KEY,
    device_ids JSON NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
