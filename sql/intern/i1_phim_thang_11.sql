-- I1. Phim khởi chiếu trong tháng 11/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
#  Liệt kê các phim có ngày khởi chiếu từ 01/11/2026 đến hết 30/11/2026.
# • Cột kết quả: title, genre, release_date.–
# • Sắp xếp: theo release_date tăng dần; cùng ngày thì theo title tăng dần.
select title,genre,release_date
from movies
where release_date >'2026-11-01 ' and release_date <='2026-11-30'
order by release_date,title;