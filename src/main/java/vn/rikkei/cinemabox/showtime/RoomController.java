package vn.rikkei.cinemabox.showtime;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {
    private final RoomService service;

    public RoomController(RoomService roomService) {
        this.service = roomService;
    }
    @GetMapping("/{id}")
    public RoomResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }
}