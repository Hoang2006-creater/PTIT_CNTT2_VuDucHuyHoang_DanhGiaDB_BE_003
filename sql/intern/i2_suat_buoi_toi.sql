-- I2. Suất chiếu buổi tối còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
# Liệt kê các suất chiếu bắt đầu từ 18:00:00 đến 23:59:59 của một ngày bất kỳ và
# còn ít nhất 1 ghế trống.
# • Cột kết quả: title (tên phim), room_name (tên phòng), start_time,
# available_seats.
# • Sắp xếp: theo start_time tăng dần; cùng giờ thì theo room_name tăng dần
select m.title, r.name as room_name , s.start_time , s.available_seats
from showtimes s
join movies m on s.movie_id = m.id
join rooms r on s.room_id = r.id
where s.start_time >='2026-12-06 18:00:00' and start_time <'2026-12-06 23:59:59'
order by start_time,room_name;
