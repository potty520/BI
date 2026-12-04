-- ============ 测试业务库表结构 ============
CREATE TABLE IF NOT EXISTS demo_sales (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_date DATE,
  region VARCHAR(32),
  province VARCHAR(32),
  city VARCHAR(32),
  category VARCHAR(32),
  product VARCHAR(64),
  salesperson VARCHAR(32),
  amount DECIMAL(14,2),
  quantity INT,
  profit DECIMAL(14,2)
) ;

-- 复杂演示：客户、商品、订单头、订单行。宽表视图把退货折进净额。
CREATE TABLE IF NOT EXISTS demo_customer (
  id INT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  level VARCHAR(16) NOT NULL,
  channel VARCHAR(16) NOT NULL,
  region VARCHAR(32) NOT NULL,
  province VARCHAR(32) NOT NULL,
  city VARCHAR(32) NOT NULL
);

CREATE TABLE IF NOT EXISTS demo_product (
  sku VARCHAR(16) PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  category VARCHAR(32) NOT NULL,
  list_price DECIMAL(12,2) NOT NULL,
  cost_rate DECIMAL(6,4) NOT NULL
);

CREATE TABLE IF NOT EXISTS demo_order (
  order_no VARCHAR(32) PRIMARY KEY,
  order_date DATE NOT NULL,
  customer_id INT NOT NULL,
  salesperson VARCHAR(32) NOT NULL,
  status VARCHAR(16) NOT NULL
);

CREATE TABLE IF NOT EXISTS demo_order_line (
  id INT PRIMARY KEY,
  order_no VARCHAR(32) NOT NULL,
  sku VARCHAR(16) NOT NULL,
  quantity INT NOT NULL,
  discount DECIMAL(6,4) NOT NULL,
  amount DECIMAL(14,2) NOT NULL,
  cost DECIMAL(14,2) NOT NULL
);

CREATE OR REPLACE VIEW v_order_detail AS
SELECT
  o.order_no,
  o.order_date,
  DATE_FORMAT(o.order_date, '%Y-%m') AS ym,
  o.salesperson,
  o.status AS order_status,
  c.name AS customer_name,
  c.level AS customer_level,
  c.channel,
  c.region,
  c.province,
  c.city,
  p.category,
  p.name AS product,
  l.quantity,
  l.discount,
  ROUND(l.amount * (CASE WHEN o.status = '部分退货' THEN 0.65 ELSE 1 END), 2) AS amount,
  l.cost,
  ROUND(l.amount * (CASE WHEN o.status = '部分退货' THEN 0.65 ELSE 1 END) - l.cost, 2) AS profit
FROM demo_order_line l
JOIN demo_order o ON o.order_no = l.order_no
JOIN demo_customer c ON c.id = o.customer_id
JOIN demo_product p ON p.sku = l.sku
WHERE o.status <> '已取消';
