# [BE] Xóa tài liệu KYC của Seller — API Contract

## Mục tiêu

Cho phép chủ shop xóa một tài liệu KYC đã upload nhầm khi hồ sơ vẫn còn có thể chỉnh sửa. Xóa phải được đồng bộ ở database, UI và object storage; không được chỉ xóa trạng thái cục bộ trên Frontend.

## Endpoint

```http
DELETE /api/v1/seller/onboarding/kyc/documents/{documentId}
```

Ví dụ:

```http
DELETE /api/v1/seller/onboarding/kyc/documents/0d126d74-3ee3-43bc-9501-2011e4d56a1a
Authorization: Bearer <access_token>
```

Không có request body.

## Authentication và authorization

- Bắt buộc `Authorization: Bearer <access_token>`.
- Chỉ `SELLER_OWNER`/chủ shop được xóa tài liệu của chính shop mình.
- Không nhận `shopId` từ client. Backend lấy shop hiện hành từ JWT/current authenticated user.
- Truy vấn document luôn phải được scope theo cả `documentId` và `shopId` của user hiện hành, ví dụ: `WHERE id = :documentId AND shop_id = :currentShopId`.
- Không được cho phép Seller Staff hoặc Seller khác xóa tài liệu nếu chưa có quyền nghiệp vụ rõ ràng.
- Không trả về `object_key`, bucket path, presigned URL, checksum hoặc dữ liệu định danh nhạy cảm trong response/log.

## Điều kiện được xóa

| Trạng thái hồ sơ KYC | Có thể xóa | Lý do |
|---|---:|---|
| `DRAFT`, `NOT_SUBMITTED` | Có | Seller đang hoàn thiện hồ sơ. |
| `NEEDS_INFO`, `REJECTED` | Có | Seller cần thay thế/bổ sung tài liệu theo phản hồi của Admin. |
| `PENDING` | Không | Hồ sơ đang được Admin thẩm định; cần tránh thay đổi dữ liệu đang xét duyệt. |
| `APPROVED` | Không | Tài liệu đã là một phần hồ sơ KYC được phê duyệt. |

Khi không được xóa do trạng thái KYC, trả `409 Conflict` với mã lỗi `KYC_DOCUMENT_DELETE_NOT_ALLOWED`.

> Nếu nghiệp vụ yêu cầu Seller được thay file trong lúc `PENDING`, cần thiết kế flow riêng: hủy/thu hồi submission, cập nhật version tài liệu, rồi submit lại. Không nên cho DELETE trực tiếp.

## Hành vi xử lý Backend

1. Xác thực JWT và tìm shop của Seller hiện hành.
2. Kiểm tra `documentId` đúng định dạng UUID (nếu hệ thống dùng UUID).
3. Tìm tài liệu theo `documentId + currentShopId`; không tìm theo `documentId` đơn lẻ.
4. Kiểm tra trạng thái KYC có cho phép xóa.
5. Thực hiện **soft delete** trong transaction, ví dụ:

   ```text
   status     = DELETED
   deleted_at = current UTC timestamp
   deleted_by = current user ID
   ```

6. Cập nhật lại tiến độ onboarding trong cùng transaction:
    - Nếu sau khi xóa thiếu document bắt buộc, đặt `steps[KYC].completed = false`.
    - Thêm blocker `KYC_DOCUMENT_REQUIRED` nếu phù hợp.
    - Không tự chuyển một hồ sơ `PENDING`/`APPROVED` về trạng thái khác vì các trạng thái này không được phép xóa theo contract.
7. Ghi audit log, không chứa tên đầy đủ/tài liệu nhạy cảm; tối thiểu gồm `action=KYC_DOCUMENT_DELETED`, `shop_id`, `document_id`, `actor_user_id`, `occurred_at`.
8. Sau khi transaction commit, phát event/outbox để worker xóa object vật lý khỏi S3/MinIO. Nếu xóa object storage thất bại, worker retry; không rollback soft delete chỉ vì retry storage thất bại.

## Response thành công — `204 No Content`

```http
HTTP/1.1 204 No Content
```

Không trả body. Sau đó FE gọi `GET /api/v1/seller/onboarding` để tải lại `kyc_documents` từ Backend.

### Idempotency

Nếu document đã ở trạng thái `DELETED`, Backend vẫn trả `204 No Content`. Điều này giúp người dùng retry request an toàn khi mạng bị ngắt sau khi server đã xử lý thành công.

## Response lỗi

### `401 Unauthorized`

Thiếu, hết hạn hoặc không hợp lệ access token.

```json
{
  "error": {
    "code": "UNAUTHORIZED",
    "message": "Authentication is required."
  }
}
```

### `404 Not Found`

Document không tồn tại hoặc không thuộc shop của Seller hiện hành. Không dùng `403` trong trường hợp này để tránh lộ sự tồn tại của tài liệu thuộc shop khác.

```json
{
  "error": {
    "code": "KYC_DOCUMENT_NOT_FOUND",
    "message": "KYC document was not found."
  }
}
```

### `409 Conflict`

Hồ sơ ở trạng thái không được thay đổi, ví dụ `PENDING` hoặc `APPROVED`.

```json
{
  "error": {
    "code": "KYC_DOCUMENT_DELETE_NOT_ALLOWED",
    "message": "KYC documents cannot be deleted while the application is pending review or approved.",
    "details": {
      "kyc_status": "PENDING"
    }
  }
}
```

### `422 Unprocessable Entity`

`documentId` sai định dạng hoặc request không hợp lệ.

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "documentId must be a valid UUID.",
    "details": {
      "field": "documentId"
    }
  }
}
```

## Tác động Frontend

Frontend đã có nút xóa và gọi endpoint này. Sau khi Backend hỗ trợ, FE phải chỉ coi xóa thành công khi nhận `2xx`; không được tự xóa local state/cache nếu request DELETE lỗi.

Luồng FE:

```text
Seller xác nhận xóa
  -> DELETE /seller/onboarding/kyc/documents/{documentId}
  -> 204
  -> GET /seller/onboarding
  -> render lại kyc_documents
```

## Acceptance criteria

- Seller Owner xóa document ở trạng thái `DRAFT` thành công và nhận `204`.
- `GET /api/v1/seller/onboarding` không còn trả document vừa xóa trong `kyc_documents`.
- Khi document bị xóa làm thiếu document bắt buộc, `KYC.completed` là `false` và có blocker phù hợp.
- Không thể xóa document khi KYC là `PENDING` hoặc `APPROVED`; nhận `409`.
- Seller A gọi `documentId` của Seller B nhận `404` và không làm thay đổi dữ liệu.
- Gọi lại DELETE với document đã xóa nhận `204`.
- Có audit log và cơ chế retry xóa object S3/MinIO sau soft delete.

## Liên kết Frontend hiện tại

- UI gọi xóa: `apps/seller/src/features/onboarding/pages/OnboardingPage.jsx` (`handleDeleteKycDoc`).
- API client: `apps/seller/src/services/seller-shop.api.js` (`deleteKycDocument`).
- Danh sách sau xóa: `GET /api/v1/seller/onboarding`, trường `kyc_documents` theo tài liệu `docs/api/seller-kyc-documents-contract.md`.
