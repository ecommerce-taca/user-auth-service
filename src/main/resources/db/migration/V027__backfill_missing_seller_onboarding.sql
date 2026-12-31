-- Restore missing onboarding rows without changing existing records or shop/KYC state.
-- Product completion belongs to the catalog service and cannot be inferred here.
INSERT INTO seller_onboarding (
    id, shop_id, current_step, profile_completed, kyc_completed,
    warehouse_completed, bank_completed, first_product_completed, blockers_json
)
SELECT UUID_TO_BIN(UUID()), legacy.id,
       CASE
           WHEN legacy.profile_done = 0 THEN 'PROFILE'
           WHEN legacy.kyc_done = 0 THEN 'KYC'
           WHEN legacy.warehouse_done = 0 THEN 'WAREHOUSE'
           WHEN legacy.bank_done = 0 THEN 'BANK'
           ELSE 'FIRST_PRODUCT'
       END,
       legacy.profile_done, legacy.kyc_done, legacy.warehouse_done, legacy.bank_done, 0,
       IF(legacy.kyc_done = 0 AND legacy.profile_done = 1,
          JSON_ARRAY('KYC_DOCUMENT_REQUIRED'), JSON_ARRAY())
FROM (
    SELECT s.id,
           CASE WHEN (s.status = 'ACTIVE' OR s.kyc_status = 'APPROVED')
                     AND CHAR_LENGTH(TRIM(s.name)) > 0
                     AND CHAR_LENGTH(TRIM(s.business_name)) > 0 THEN 1 ELSE 0 END AS profile_done,
           CASE WHEN s.kyc_status IN ('PENDING', 'APPROVED') THEN 1 ELSE 0 END AS kyc_done,
           CASE WHEN s.warehouse_snapshot IS NOT NULL
                     AND JSON_TYPE(s.warehouse_snapshot) = 'OBJECT'
                     AND JSON_CONTAINS_PATH(s.warehouse_snapshot, 'all', '$.warehouse_name', '$.address') = 1
                THEN 1 ELSE 0 END AS warehouse_done,
           CASE WHEN CHAR_LENGTH(TRIM(s.bank_code)) > 0 AND CHAR_LENGTH(TRIM(s.bank_name)) > 0
                     AND CHAR_LENGTH(TRIM(s.bank_account_name)) > 0
                     AND s.bank_account_last4 REGEXP '^[0-9]{4}$'
                     AND OCTET_LENGTH(s.bank_account_ciphertext) > 0 AND CHAR_LENGTH(TRIM(s.bank_key_version)) > 0
                THEN 1 ELSE 0 END AS bank_done
    FROM shops s
    LEFT JOIN seller_onboarding o ON o.shop_id = s.id
    WHERE o.id IS NULL AND s.deleted_at IS NULL AND s.status <> 'DELETED'
) legacy;
