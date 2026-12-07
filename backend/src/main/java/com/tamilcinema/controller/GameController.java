package com.tamilcinema.controller;

import com.tamilcinema.dto.*;
import com.tamilcinema.service.GameService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) { this.gameService = gameService; }

    @PostMapping("/create/{roomId}")
    public ResponseEntity<GameResponse> create(@PathVariable Long roomId,
                                                @RequestHeader("X-Player-Token") String hostToken) {
        return ResponseEntity.ok(gameService.createGame(roomId, hostToken));
    }

    @GetMapping("/{gameId}")
    public ResponseEntity<GameResponse> getGame(@PathVariable Long gameId) {
        return ResponseEntity.ok(gameService.getGame(gameId));
    }

    @PostMapping("/{gameId}/rank")
    public ResponseEntity<Void> submitRanking(@PathVariable Long gameId,
                                               @RequestBody RankingRequest request) {
        gameService.submitRanking(gameId, request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{gameId}/results")
    public ResponseEntity<List<GameResultResponse>> getResults(@PathVariable Long gameId) {
        return ResponseEntity.ok(gameService.getResults(gameId));
    }
}
