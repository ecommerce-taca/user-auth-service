# KYC storage with MinIO

Copy the KYC variables from `.env.example` into the service's existing `.env`.
Use a unique local access key and a secret of at least eight characters.
Keep the existing database, JWT and other service secrets.

Run from `auth-user-service`.

```powershell
docker compose up --build -d
docker compose logs -f user-service
```

Compose passes `KYC_STORAGE_DOCKER_INTERNAL_ENDPOINT` (default
`http://minio:9000`) to the application as its internal endpoint.
`KYC_STORAGE_PUBLIC_ENDPOINT` defaults to `http://localhost:9000` and is
the host used when signing browser URLs. Set it to a reachable HTTPS origin
for remote browsers. A proxy must preserve the signed Host and request path.
Set `KYC_STORAGE_CORS_ORIGINS` to the comma-separated frontend origins.
The MinIO console is available at `http://localhost:9001`.

The local initializer creates the bucket if absent and adds a one-day
expiry rule for the temporary `private/kyc/` prefix. New buckets are private.
If reusing a bucket, verify its existing policy does not grant anonymous
access. The `private/kyc-sealed/` prefix is outside the expiry rule.
For a host-run application, set both endpoint variables to
`http://localhost:9000` and optionally set
`KYC_STORAGE_INITIALIZE_LOCAL_BUCKET=true`.

The Seller uploads directly with the returned PUT URL and required headers,
then calls complete. The service copies the upload to a private key, checks
HEAD size and content type and hashes the copied bytes. Admin GET URLs
point to the verified copy. The outbox deletes the object on deletion and
also removes the temporary upload after completion. Reused PUT URLs can
recreate temporary objects until expiry, so the staging expiry rule matters.

For production, provision a private, unversioned bucket and restricted
service credentials with object read, write, copy and delete permissions.
Configure lifecycle expiry for the temporary prefix separately. Local bucket
initialization is opt-in and only runs under the local profile. If bucket
versioning is enabled, ordinary DELETE creates a delete marker and requires
separate noncurrent-version retention and purge management.

Run the real MinIO flow test with Docker available.

```powershell
.\mvnw.cmd "-Dtest=MinioKycFlowIntegrationTest,OutboxPublisherServiceTest" clean test
```
