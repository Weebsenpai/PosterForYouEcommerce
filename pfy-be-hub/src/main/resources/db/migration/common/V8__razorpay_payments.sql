ALTER TABLE orders ADD COLUMN razorpay_order_id   VARCHAR(40);
ALTER TABLE orders ADD COLUMN razorpay_payment_id VARCHAR(40);
ALTER TABLE orders ADD COLUMN paid_at             TIMESTAMP;
CREATE INDEX IF NOT EXISTS ix_orders_rzp_order ON orders (razorpay_order_id);
