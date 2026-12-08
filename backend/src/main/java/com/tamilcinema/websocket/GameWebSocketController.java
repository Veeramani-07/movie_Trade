package com.tamilcinema.websocket;

import com.tamilcinema.dto.PlayerResponse;
import com.tamilcinema.dto.RankingRequest;
import com.tamilcinema.entity.Player;
import com.tamilcinema.service.GameService;
import com.tamilcinema.service.RoomService;
import org.springframework.messaging.handler.annotation.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import java.util.Map;

@Controller
public class GameWebSocketController {

    private final SimpMessagingTemplate messagingTemplate;
    private final RoomService roomService;
    private final GameService gameService;

    public GameWebSocketController(SimpMessagingTemplate messagingTemplate,
                                    RoomService roomService, GameService gameService) {
        this.messagingTemplate = messagingTemplate;
        this.roomService = roomService;
        this.gameService = gameService;
    }

    @MessageMapping("/room/{roomCode}/join")
    public void playerJoined(@DestinationVariable String roomCode,
                              @Payload Map<String, String> payload) {
        String username = payload.get("username");
        messagingTemplate.convertAndSend("/topic/room/" + roomCode,
            Map.of("event", "PLAYER_JOINED", "username", username,
                   "players", roomService.getPlayers(roomService.getRoomEntityByCode(roomCode).getId())));
    }

    @MessageMapping("/room/{roomCode}/ready")
    public void playerReady(@DestinationVariable String roomCode,
                             @Payload Map<String, String> payload) {
        String playerToken = payload.get("playerToken");
        boolean ready = Boolean.parseBoolean(payload.getOrDefault("ready", "true"));
        roomService.setPlayerReady(playerToken, ready);
        Player player = roomService.getPlayerByToken(playerToken);
        messagingTemplate.convertAndSend("/topic/room/" + roomCode,
            Map.of("event", "PLAYER_READY", "username", player.getUsername(), "ready", ready,
                   "players", roomService.getPlayers(player.getRoom().getId())));
    }

    @MessageMapping("/room/{roomCode}/leave")
    public void playerLeft(@DestinationVariable String roomCode,
                            @Payload Map<String, String> payload) {
        String playerToken = payload.get("playerToken");
        Player player = roomService.getPlayerByToken(playerToken);
        String username = player.getUsername();
        roomService.leaveRoom(playerToken);
        messagingTemplate.convertAndSend("/topic/room/" + roomCode,
            Map.of("event", "PLAYER_LEFT", "username", username));
    }

    @MessageMapping("/room/{roomCode}/start")
    public void roomGameStarted(@DestinationVariable String roomCode,
                                 @Payload Map<String, Object> payload) {
        messagingTemplate.convertAndSend("/topic/room/" + roomCode,
            Map.of("event", "GAME_STARTED", "gameId", payload.get("gameId")));
    }

    @MessageMapping("/game/{gameId}/rank")
    public void submitRanking(@DestinationVariable Long gameId,
                               @Payload RankingRequest request) {
        gameService.submitRanking(gameId, request);
        Player player = roomService.getPlayerByToken(request.getPlayerToken());
        messagingTemplate.convertAndSend("/topic/game/" + gameId,
            Map.of("event", "RANKING_SUBMITTED",
                   "username", player.getUsername(),
                   "completionStatus", player.getCompletionStatus().name()));

        boolean allDone = roomService.getPlayers(player.getRoom().getId()).stream()
            .allMatch(p -> "COMPLETED".equals(p.getCompletionStatus()));
        if (allDone) {
            messagingTemplate.convertAndSend("/topic/game/" + gameId,
                Map.of("event", "GAME_COMPLETED", "results", gameService.getResults(gameId)));
        }
    }

    @MessageMapping("/game/{gameId}/start")
    public void gameStarted(@DestinationVariable Long gameId,
                             @Payload Map<String, Object> payload) {
        messagingTemplate.convertAndSend("/topic/game/" + gameId,
            Map.of("event", "GAME_STARTED", "gameId", gameId));
    }
}
