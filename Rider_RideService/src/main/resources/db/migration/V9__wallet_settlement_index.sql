-- Lets the settlement job find wallet-paid rides awaiting payment without scanning finished rides.
CREATE INDEX IF NOT EXISTS idx_ride_requests_wallet_settlement ON ride_requests (created_at)
    WHERE status = 'PAYMENT_PENDING' AND lower(payment_method) = 'wallet';
