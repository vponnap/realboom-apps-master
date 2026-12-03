# Realboom deployment ports

Host ports only. Container ports are unchanged, so service-to-service calls use `realboom-*-container:<container port>`.

## Backend services

| Port | Service | Port | Service |
|---|---|---|---|
| 9100 | ServiceRegistry | 9111 | NMS |
| 9101 | ApiGateway | 9112 | OnboardingService |
| 9102 | ConfigService | 9113 | PaymentService |
| 9103 | UAM | 9114 | PricingService |
| 9104 | DMS | 9115 | RideService |
| 9105 | Admin | 9116 | SearchAPI |
| 9106 | AuditService | 9117 | SearchAPI management |
| 9107 | CustomerService | 9118 | TrainService |
| 9108 | DispatchService | 9119 | WorkflowService |
| 9109 | DriverEarningsService | 9120 | MatrimonyAPIService |
| 9110 | LocationService | 9121 | WalletService |
| 9122 | ReportService | 9124 | FranchiseService |

## Frontends

| Port | Frontend |
|---|---|
| 8101 | Web |
| 8102 | AdminWeb |
| 8103 | CustomerApp |
| 8104 | DriverApp |
| 105 | MatrimonyWeb |
| 106 | MatrimonyCustomer |
| 8105 | WalletWeb |
| 8106 | ReportsWeb |

## Observability (metrics)

| Port | Component |
|---|---|
| 9190 | Prometheus |
| 3010 | Grafana |
| (internal) 4318 / 8889 | OpenTelemetry Collector: services push OTLP metrics to `realboom-otel-collector:4318`; Prometheus scrapes `:8889` |




















Limit	Default	Environment variable
Wait between two codes to the same address	30 seconds	UAM_OTP_RESEND_COOLDOWN_SECONDS
Codes to the same address in one hour	5	UAM_OTP_MAX_SENDS_PER_HOUR
Wrong guesses before the code is cancelled	5	UAM_OTP_MAX_VERIFY_ATTEMPTS
How long a code is valid	5 minutes	UAM_OTP_EXPIRY_MINUTES
