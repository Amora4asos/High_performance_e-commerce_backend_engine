INSERT INTO users (id, username, email, password, balance, created_at, updated_at)
VALUES
    (1, 'ahmed', 'ahmed@email.com', 'password123', 5000.0, NOW(), NOW()),
    (2, 'sara', 'sara@email.com', 'password123', 3000.0, NOW(), NOW());

INSERT INTO products (id, name, price, stock_quantity, version, created_at, updated_at)
VALUES
    (1, 'iPhone 15 Pro', 3000.0, 5, 0, NOW(), NOW()),
    (2, 'AirPods Pro', 800.0, 100, 0, NOW(), NOW());