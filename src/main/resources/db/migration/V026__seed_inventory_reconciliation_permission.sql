-- Cross-service admin RBAC alignment (Phase 1):
-- 1. Seed inventory.reconciliation.read (enforced by inventory-services AuthorizationPolicy.requireAdminStepUp)
--    and grant it to SUPER_ADMIN only (least privilege).
-- 2. Grant SEARCH_ADMIN (seeded in V025, enforced by search-service) to CATALOG_ADMIN so catalog
--    administrators can operate search index status/reindex in alignment with AdminSidebar route access.
--
-- Note:
-- - FINANCE_OPS and CATALOG_ADMIN authorization on payment-wallet-service and Product-Catalog-Service
--   is role-based (FINANCE_OPS / CATALOG_ADMIN + SUPER_ADMIN), not custom permission-key based.
-- - Do NOT create a synthetic ADMIN role; SUPER_ADMIN is the canonical system role in V012.
-- - MFA Step-Up enforcement in inventory-services, payment-wallet-service, and checkout-service is unchanged.

INSERT INTO permissions
(
    id,
    permission_key,
    scope_type,
    description
)
VALUES
(
    UNHEX(REPLACE('019b0000-0000-7000-8000-000000001303', '-', '')),
    'inventory.reconciliation.read',
    'SYSTEM',
    'Read inventory reconciliation reports (enforced by inventory-services with MFA step-up).'
);

INSERT INTO role_permissions
(
    role_id,
    permission_id,
    granted_by
)
SELECT
    r.id,
    p.id,
    NULL
FROM
(
    SELECT 'SUPER_ADMIN' AS role_key, 'inventory.reconciliation.read' AS permission_key
    UNION ALL
    SELECT 'CATALOG_ADMIN', 'SEARCH_ADMIN'
) matrix
JOIN roles r
    ON r.role_key = matrix.role_key
JOIN permissions p
    ON p.permission_key = matrix.permission_key;
