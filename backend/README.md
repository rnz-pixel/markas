# Backend

API untuk fitur tim saja. Slot akun dan sesi Muse tetap lokal di perangkat,
backend tidak pernah menyimpan kredensial akun Muse pengguna.

Stack rencana: Kotlin + Ktor, PostgreSQL, migrasi Flyway, WebSocket untuk
ruang divisi dan mention, RBAC untuk admin/member, approval inbox manual.

Endpoint awal yang dirancang di `docs/openapi.yaml` pada milestone M3:
auth, rooms, messages, polls, content-stock, skills, stats, approvals.
