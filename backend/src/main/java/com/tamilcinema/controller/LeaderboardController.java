package com.tamilcinema.controller;

import com.tamilcinema.service.GameService;
import com.tamilcinema.service.MovieService;
import com.tamilcinema.service.RoomService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/leaderboard")
public class LeaderboardController {

    private final GameService gameService;
    private final RoomService roomService;
    private final MovieService movieService;

    public LeaderboardController(GameService gameService, RoomService roomService, MovieService movieService) {
        this.gameService = gameService; this.roomService = roomService; this.movieService = movieService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getGlobalStats() {
        return ResponseEntity.ok(Map.of(
            "totalMovies", movieService.getTotalMovieCount(),
            "totalGamesPlayed", gameService.getTotalGamesPlayed(),
            "activeRooms", roomService.getActiveRooms(),
            "totalRooms", roomService.getTotalRooms()
        ));
    }

    @GetMapping("/room/{roomId}")
    public ResponseEntity<?> getRoomLeaderboard(@PathVariable Long roomId) {
        return ResponseEntity.ok(gameService.getResults(gameService.getLatestGameIdForRoom(roomId)));
    }
}
