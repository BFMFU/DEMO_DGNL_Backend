# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/showtimes/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú: Các phần được bổ sung trong lượt có AI hỗ trợ được ghi ở Pha 2.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Mỗi lần đặt vé lấy khóa ghi bi quan (`PESSIMISTIC_WRITE`) trên bản ghi suất chiếu trước khi kiểm tra số ghế. Transaction giữ khóa đến khi commit hoặc rollback, nên yêu cầu kế tiếp cho cùng suất đọc số ghế đã cập nhật. Các suất khác nhau dùng các khóa riêng, còn ràng buộc `CHECK (available_seats >= 0)` bảo vệ dữ liệu ngay tại cơ sở dữ liệu. Test gửi 12 yêu cầu cùng đặt 4 ghế và kiểm tra có đúng 4 vé xác nhận, 8 phản hồi thiếu ghế, 0 ghế còn lại.

### Cách bạn hoàn tác khi thanh toán lỗi

Việc trừ ghế, gọi `PaymentGateway.charge` và lưu vé chạy trong cùng transaction. Vé chỉ được lưu sau khi nhận mã thanh toán. Khi cổng thanh toán ném `PaymentFailedException`, Spring rollback transaction và bộ xử lý lỗi chung trả HTTP 402 `PAYMENT_FAILED`. Test đọc trực tiếp H2 sau phản hồi để kiểm tra số ghế giữ nguyên và không phát sinh bản ghi vé.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- `BookingIntegrationTest.thanhToanThatBaiHoanTacDatVe` kiểm tra HTTP 402 và dữ liệu giữ nguyên khi số tiền vượt hạn mức.
- `BookingIntegrationTest.datDongThoiBanDungSoGheConLai` kiểm tra số vé xác nhận, số yêu cầu thiếu ghế và số ghế còn lại.
- `BookingIntegrationTest.datDongThoiLanThanhToanThatBaiVanGiuDungSoGhe` kiểm tra mã phản hồi, số vé và số ghế khi đặt đồng thời trên hai suất, có giao dịch bị từ chối.
- `BookingIntegrationTest.huyDongThoiChiTraGheMotLan` kiểm tra làm tròn tiền vé GOLD và chỉ trả ghế một lần khi hai yêu cầu cùng huỷ một vé.
- `BookingIntegrationTest.coSoDuLieuTuChanSoGheAm` kiểm tra H2 từ chối cập nhật trực tiếp số ghế thành số âm.
- `CatalogIntegrationTest.xemSuatChieuTraDungThongTinVaDinhDang` kiểm tra dữ liệu suất chiếu, định dạng giờ và lỗi 404.
- `CatalogIntegrationTest.taoDocVaPhanTrangKhachHang` kiểm tra tạo khách mặc định STANDARD, xem chi tiết, trang cuối và trang vượt giới hạn.
- `CatalogIntegrationTest.loiKhachHangTraDungMaVaChiTiet` kiểm tra dữ liệu sai quy tắc, email trùng, JSON hỏng, sai kiểu dữ liệu và tham số phân trang sai.

Kết quả `mvn verify`: cả 10 test (gồm hai test mẫu) đều đạt và đóng gói JAR thành công. Chạy riêng sáu tệp SQL trên H2 với dữ liệu mẫu, đối chiếu cột, số liệu và thứ tự kết quả, đồng thời thử các thao tác ghi vi phạm ràng buộc.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Đọc đề PDF và hoàn thiện SQL, API suất chiếu và API khách hàng còn thiếu. | Sinh sáu lệnh SQL và các lớp controller, service, DTO theo API mẫu. | Giữ truy vấn theo khóa và điều kiện nghiệp vụ, dùng Bean Validation cho body khách hàng. Chạy test tích hợp để so giá trị, mã lỗi và kết quả phân trang với đề. |
| 2 | Hoàn thiện phần đặt vé, kể cả yêu cầu đồng thời và thanh toán lỗi. | Khóa ghi trên từng suất chiếu, dùng cùng transaction để trừ ghế và lưu vé sau khi cổng thanh toán trả mã. | Giữ khóa ở cơ sở dữ liệu và kiểm chứng bằng test gửi 12 yêu cầu cho 4 ghế, test có thanh toán lỗi và truy vấn H2 sau mỗi tình huống. |
| 3 | Hoàn thiện phần nâng cao về huỷ vé và ràng buộc số ghế. | Khóa bản ghi vé trong luồng huỷ, khóa suất chiếu trước khi trả ghế và thêm CHECK cho số ghế. | Giữ các khóa và CHECK. Test huỷ đồng thời xác nhận ghế chỉ được trả một lần, test JDBC xác nhận H2 chặn cập nhật ghế âm. |
