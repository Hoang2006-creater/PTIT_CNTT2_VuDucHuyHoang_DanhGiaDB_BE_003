-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
# Liệt kê các vé CONFIRMED của những khách có hạng thành viên GOLD.
# • Cột kết quả: booking_id, full_name, title (tên phim), total_amount.
# • Sắp xếp: total_amount giảm dần; bằng nhau thì theo booking_id tăng dần.
select b.id, c.full_name ,m.title , b.total_amount
from bookings b
join customers c on c.id=b.customer_id
join showtimes s on s.id = b.showtime_id
join movies m on m.id=s.movie_id
where b.status = 'CONFIRMED' and c.member_level='GOLD'
order by b.total_amount desc ,b.id