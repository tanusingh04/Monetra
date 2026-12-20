package com.payflow.api.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Shared test cleanup helper for @SpringBootTest classes sharing the H2 test database.
 * Drops immutability triggers and deletes tables in strict child-to-parent foreign-key order
 * so tests pass regardless of JUnit / Surefire class execution order (macOS APFS vs Linux ext4).
 */
public final class IntegrationTestDbCleaner {

    private static final String[] IMMUTABILITY_TRIGGERS = {
            "trg_immutable_merkle_leaves",
            "trg_immutable_merkle_batches",
            "trg_immutable_fraud_proofs",
            "trg_immutable_reputation_events",
            "trg_immutable_ledger_entries"
    };

    private static final String[] TABLES_CHILD_TO_PARENT = {
            "ledger_merkle_leaves",
            "ledger_merkle_batches",
            "offline_protected_settlements",
            "offline_rejected_receipts",
            "offline_fraud_proofs",
            "offline_transactions",
            "offline_allowances",
            "device_enrollments",
            "outbox_events",
            "idempotency_keys",
            "reconciliation_reports",
            "ledger_entries",
            "payments",
            "wallets",
            "reputation_events",
            "user_reputation",
            "notifications",
            "users"
    };

    private IntegrationTestDbCleaner() {}

    public static void clean(JdbcTemplate jdbcTemplate) {
        for (String trigger : IMMUTABILITY_TRIGGERS) {
            try {
                jdbcTemplate.execute("DROP TRIGGER IF EXISTS " + trigger);
            } catch (Exception ignored) {
                // Trigger may not have been registered in the current test context yet
            }
        }
        for (String table : TABLES_CHILD_TO_PARENT) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
    }
}
