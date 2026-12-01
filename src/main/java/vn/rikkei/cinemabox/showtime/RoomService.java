package vn.rikkei.cinemabox.showtime;

public class RoomService {
    private final RoomRepository roomRepository;
    private final ShowtimeRepository  showtimeRepository;

    public RoomService(RoomRepository roomRepository, ShowtimeRepository showtimeRepository) {
        this.roomRepository = roomRepository;
        this.showtimeRepository = showtimeRepository;
    }

    public RoomResponse getById (Long id){
        Room room = roomRepository.findById(id).orElseThrow(()->new NotFoundException('Khong tim thay'));
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getTotalSeats(),
                showtimeRepository.countByRoomId(id)
        );
    }
}
