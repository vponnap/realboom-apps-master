-- App-wide security policy (session-timeout minutes, password-rotation days) - a
-- single configurable row, not per-user. sessionTimeoutMinutes is enforced as a real
-- idle timeout in JwtAuthenticationFilter; passwordRotationDays only drives a soft
-- nudge (AccountSelfResponse.passwordRotationDue).

CREATE TABLE `security_policy` (
  `id` varchar(255) NOT NULL,
  `session_timeout_minutes` int NOT NULL,
  `password_rotation_days` int NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `updated_by_user_id` varchar(255) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
