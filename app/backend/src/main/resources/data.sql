MERGE INTO tinh (id, ten) KEY(id) VALUES
    (1, 'Quảng Nam'),
    (2, 'Lâm Đồng'),
    (3, 'Kiên Giang'),
    (4, 'Ninh Bình'),
    (5, 'Yên Bái'),
    (6, 'Quảng Ninh'),
    (7, 'Hồ Chí Minh'),
    (8, 'Lào Cai');

MERGE INTO loai_dia_diem (id, ten) KEY(id) VALUES
    (1, 'Thiên nhiên'),
    (2, 'Di tích văn hóa'),
    (3, 'Nghỉ dưỡng biển'),
    (4, 'Ẩm thực');

MERGE INTO dia_diem (id, ten, dia_chi, tinh_id, loai_id, mo_ta) KEY(id) VALUES
    (1, 'Đồi chè Cầu Đất', 'Đà Lạt, Lâm Đồng', 2, 1,
     'Điểm tham quan với những đồi chè và cảnh quan cao nguyên.'),
    (3, 'Thác Datanla', 'Đà Lạt, Lâm Đồng', 2, 1,
     'Điểm tham quan thác nước trong khu vực rừng thông.'),
    (5, 'Cù Lao Chàm', 'Hội An, Quảng Nam', 1, 3,
     'Gợi ý cho chuyến đi khám phá biển đảo.');

-- Common demo places use the same names and addresses as Android's Room seed.
MERGE INTO dia_diem (id, ten, dia_chi, tinh_id, loai_id, mo_ta, vi_do, kinh_do, hinh_anh, gia_ve) KEY(id) VALUES
    (4, 'Phố cổ Hội An', 'Phường Minh An, Thành phố Hội An, Tỉnh Quảng Nam', 1, 2,
     'Đô thị cổ bên sông Hoài với kiến trúc nhà cổ rêu phong, đèn lồng rực rỡ về đêm.', 15.8801, 108.3380, 'img_hoi_an', 80000),
    (6, 'Bãi Sao Phú Quốc', 'Phường An Thới, Thành phố Phú Quốc, Tỉnh Kiên Giang', 3, 3,
     'Bãi cát trắng mịn và nước biển trong.', 10.0564, 104.0353, 'img_phu_quoc', 0),
    (7, 'Quần thể danh thắng Tràng An', 'Xã Trường Yên, Huyện Hoa Lư, Tỉnh Ninh Bình', 4, 2,
     'Quần thể danh thắng với hệ thống hang động và núi đá vôi.', 20.2506, 105.9745, 'img_trang_an', 250000),
    (8, 'Ruộng bậc thang Mù Cang Chải', 'Huyện Mù Cang Chải, Tỉnh Yên Bái', 5, 1,
     'Ruộng bậc thang trên những sườn đồi Tây Bắc.', 21.8492, 104.0864, 'img_ruong_bac_thang', 0),
    (9, 'Đồi Đa Phú', 'Thành phố Đà Lạt, Tỉnh Lâm Đồng', 2, 1,
     'Địa điểm ngắm bình minh và rừng thông ở Đà Lạt.', 11.9404, 108.4583, 'img_da_lat', 0),
    (10, 'Vịnh Hạ Long', 'Thành phố Hạ Long, Tỉnh Quảng Ninh', 6, 3,
     'Vịnh biển với nhiều đảo đá vôi.', 20.9101, 107.1839, 'img_ha_long', 290000),
    (11, 'Chợ Bến Thành', 'Quận 1, Thành phố Hồ Chí Minh', 7, 4,
     'Chợ ở trung tâm thành phố với nhiều món ăn và quầy hàng.', 10.7725, 106.6980, 'img_cho_ben_thanh', 0),
    (12, 'Đỉnh Fansipan', 'Thị xã Sa Pa, Tỉnh Lào Cai', 8, 1,
     'Đỉnh núi trên dãy Hoàng Liên Sơn.', 22.3033, 103.7750, 'img_fansipan', 800000);
