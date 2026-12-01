-- F2. Số phim và số vé theo thể loại (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select m.genre ,
   coalesce(sum(m.genre),0) as so_phim ,
    coalesce(sum(b.quantity),0) as so_ve
from movies m
left join showtimes s on m.id = s.movie_id
left join bookings b on b.showtime_id = s.id and b.status = 'CONFIRMED'
group by m.id ,m.title
order by so_ve desc,m.genre
