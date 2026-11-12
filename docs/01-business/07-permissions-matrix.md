# Ma trận quyền HTTP — thiết kế

| Nhóm | Quyền nghiệp vụ |
|---|---|
| ADMIN | Quản trị và thao tác office |
| ACCOUNTANT | Kế toán, hóa đơn, thanh toán |
| DISPATCHER | Điều phối load, trip, xe và hồ sơ driver |
| PAYROLL, PAYROLL_MANAGER | Thanh toán lương và báo cáo payroll |

Q-01: driver là hồ sơ do office quản lý, không đăng nhập, không có API self-service. Hiện trạng triển khai [Partial – trái Q1]; Q-17 [private]. Chi tiết matcher và phát hiện ở repo private.
