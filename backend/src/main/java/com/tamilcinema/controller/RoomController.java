package com.tamilcinema.controller;

import com.tamilcinema.dto.*;
import com.tamilcinema.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) { this.roomService = roomService; }

    @PostMapping("/create")
    public ResponseEntity<RoomResponse> create(@Valid @RequestBody CreateRoomRequest request) {
        return ResponseEntity.ok(roomService.createRoom(request));
    }

    @PostMapping("/join")
    public ResponseEntity<RoomResponse> join(@Valid @RequestBody JoinRoomRequest request) {
        return ResponseEntity.ok(roomService.joinRoom(request));
    }

    @GetMapping("/code/{roomCode}")
    public ResponseEntity<RoomResponse> getByCode(@PathVariable String roomCode) {
        return ResponseEntity.ok(roomService.getRoomByCode(roomCode));
    }

    @GetMapping("/{roomId}")
    public ResponseEntity<RoomResponse> getById(@PathVariable Long roomId) {
        return ResponseEntity.ok(roomService.getRoomById(roomId));
    }

    @GetMapping("/{roomId}/players")
    public ResponseEntity<List<PlayerResponse>> getPlayers(@PathVariable Long roomId) {
        return ResponseEntity.ok(roomService.getPlayers(roomId));
    }

    @PostMapping("/{roomId}/leave")
    public ResponseEntity<Void> leave(@RequestHeader("X-Player-Token") String playerToken) {
        roomService.leaveRoom(playerToken);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/ready")
    public ResponseEntity<Void> setReady(@RequestHeader("X-Player-Token") String playerToken,
                                          @RequestParam boolean ready) {
        roomService.setPlayerReady(playerToken, ready);
        return ResponseEntity.ok().build();
    }
}
