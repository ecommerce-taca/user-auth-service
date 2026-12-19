# [BE] Seller KYC Documents API Contract

## Mục tiêu

Sau khi Seller upload và xác nhận tài liệu qua:

```http
POST /api/v1/seller/onboarding/kyc/documents/complete
```

Frontend cần đọc lại danh sách tài liệu KYC đã được lưu từ database để hiển thị ở bước KYC, kể cả sau khi refresh trang hoặc đăng nhập lại.

## API cần bổ sung/cập nhật

Không cần tạo endpoint mới nếu hệ thống đã có:

```http
GET /api/v1/seller/onboarding
```

Backend bổ sung trường `kyc_documents` vào response của endpoint này.

Frontend hiện gọi endpoint trên qua `getOnboardingProgress()` và đọc `response.kyc_documents`.

## Authentication và authorization

- Yêu cầu header `Authorization: Bearer <access_token>`.
- Chỉ Seller Owner/chủ shop được đọc tài liệu của chính shop đó.
- Không nhận `shopId` từ client; Backend xác định shop từ JWT/current authenticated user.
- User không có shop hoặc không sở hữu shop trả `403 Forbidden` hoặc `404 Not Found` theo convention hiện hữu.
- Không trả trực tiếp `object_key`, đường dẫn bucket nội bộ, hoặc URL object storage không ký.

## Response thành công — `200 OK`

```json
{
  "data": {
    "shop_id": "01912f49-7a1b-7c12-9c55-8b1c34a6d921",
    "current_step": "KYC",
    "shop_status": "DRAFT",
    "kyc_status": "DRAFT",
    "steps": [
      { "key": "PROFILE", "completed": true },
      { "key": "KYC", "completed": true },
      { "key": "WAREHOUSE", "completed": false },
      { "key": "BANK", "completed": false },
      { "key": "FIRST_PRODUCT", "completed": false }
    ],
    "blockers": [],
    "kyc_documents": [
      {
        "id": "0d126d74-3ee3-43bc-9501-2011e4d56a1a",
        "document_type": "BUSINESS_REGISTRATION",
        "original_file_name": "giay-phep-kinh-doanh.pdf",
        "content_type": "application/pdf",
        "size_bytes": 1829342,
        "status": "UPLOADED",
        "uploaded_at": "2026-10-25T10:15:30Z"
      }
    ]
  }
}
```

## Quy ước các trường `kyc_documents`

| Trường | Kiểu | Bắt buộc | Ghi chú |
|---|---|---|---|
| `id` | UUID/string | Có | ID tài liệu, dùng làm key UI và gọi API xóa. |
| `document_type` | enum | Có | Hiện FE dùng `BUSINESS_REGISTRATION`; có thể mở rộng `ID_CARD_FRONT`, `ID_CARD_BACK`, `BANK_STATEMENT`. |
| `original_file_name` | string | Có | Tên file gốc để hiển thị. |
| `content_type` | string | Có | Ví dụ: `application/pdf`, `image/jpeg`, `image/png`. |
| `size_bytes` | number | Có | Dung lượng file theo byte. |
| `status` | enum | Có | `PENDING_UPLOAD`, `UPLOADED`, `VERIFYING`, `VERIFIED`, `REJECTED`, `DELETED`. |
| `uploaded_at` | ISO-8601 UTC | Có | Thời điểm Backend xác nhận upload thành công. |
| `rejection_reason` | string/null | Không | Chỉ trả khi tài liệu bị từ chối; không chứa dữ liệu nhạy cảm. |

## Quy tắc dữ liệu

1. Chỉ trả tài liệu chưa bị xóa mềm (`status != DELETED`).
2. Sắp xếp theo `uploaded_at DESC`, hoặc theo thứ tự nghiệp vụ thống nhất.
3. Sau khi `complete` thành công, document phải được ghi DB trong cùng luồng nghiệp vụ; request `GET /seller/onboarding` ngay sau đó phải nhìn thấy tài liệu.
4. `KYC.completed = true` khi có đủ document bắt buộc theo loại hình kinh doanh.
5. Khi chưa có tài liệu, trả mảng rỗng, không trả `null`.

```json
{
  "data": {
    "shop_id": "01912f49-7a1b-7c12-9c55-8b1c34a6d921",
    "kyc_status": "DRAFT",
    "kyc_documents": []
  }
}
```

## Cập nhật API complete (khuyến nghị)

Để Frontend cập nhật UI ngay lập tức mà không cần gọi lại API, `POST /seller/onboarding/kyc/documents/complete` nên trả document vừa tạo:

```json
{
  "data": {
    "document": {
      "id": "0d126d74-3ee3-43bc-9501-2011e4d56a1a",
      "document_type": "BUSINESS_REGISTRATION",
      "original_file_name": "giay-phep-kinh-doanh.pdf",
      "content_type": "application/pdf",
      "size_bytes": 1829342,
      "status": "UPLOADED",
      "uploaded_at": "2026-10-25T10:15:30Z"
    }
  }
}
```

`GET /seller/onboarding` vẫn bắt buộc trả `kyc_documents` để xử lý refresh trang và đăng nhập lại.

## Xem/tải tài liệu (định hướng mở rộng)

Không trả URL xem/tải trực tiếp trong API danh sách vì tài liệu KYC là dữ liệu nhạy cảm. Nếu Seller cần xem lại file, bổ sung API riêng:

```http
POST /api/v1/seller/onboarding/kyc/documents/{documentId}/view-url
```

API kiểm tra ownership rồi trả presigned URL có thời hạn ngắn, ví dụ 5 phút. Không lưu URL này vào database.

## Acceptance criteria

- `GET /api/v1/seller/onboarding` trả đúng `kyc_documents`.
- Sau `POST .../complete`, gọi lại GET thấy document vừa upload.
- Refresh trang Seller vẫn hiển thị đúng danh sách từ Backend, không phụ thuộc `localStorage`.
- Seller A không thể đọc document của Seller B.
- Không lộ `object_key`, bucket path hoặc URL object storage cố định.
- Trả `[]` khi không có tài liệu.

## Liên kết Frontend

Frontend đã có logic đọc `kyc_documents` từ `GET /seller/onboarding` trong `apps/seller/src/services/seller-shop.api.js` (`getKycDocuments`). Backend triển khai đúng contract này sẽ không cần thay đổi luồng Frontend chính.
