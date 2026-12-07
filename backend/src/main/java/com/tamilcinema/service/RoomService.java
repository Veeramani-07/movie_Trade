package com.tamilcinema.service;

import com.tamilcinema.dto.*;
import com.tamilcinema.entity.*;
import com.tamilcinema.exception.ResourceNotFoundException;
import com.tamilcinema.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RoomService {

    private final RoomRepository roomRepository;
    private final PlayerRepository playerRepository;

    public RoomService(RoomRepository roomRepository, PlayerRepository playerRepository) {
        this.roomRepository = roomRepository;
        this.playerRepository = playerRepository;
    }

    @Transactional
    public RoomResponse createRoom(CreateRoomRequest request) {
        Room room = new Room();
        room.setRoomCode(generateRoomCode());
        room.setRoomName(request.getRoomName());
        room.setLanguage(request.getLanguage());
        room.setGenreIds(request.getGenreIds());
        room.setActorCategory(request.getActorCategory());
        room.setDirectorCategory(request.getDirectorCategory());
        room.setTechnicalCategory(request.getTechnicalCategory());
        room.setMinBudget(request.getMinBudget());
        room.setMaxBudget(request.getMaxBudget());
        room.setIncludeUnknownBudget(request.getIncludeUnknownBudget());
        room.setTotalMovies(request.getTotalMovies());
        room.setShuffleMode(request.getShuffleMode());
        room.setGameType(request.getGameType());
        room.setMaxPlayers(request.getMaxPlayers());

        String hostToken = UUID.randomUUID().toString();
        room.setHostPlayerToken(hostToken);
        room = roomRepository.save(room);

        Player host = new Player();
        host.setUsername(request.getUsername());
        host.setRoom(room);
        host.setPlayerToken(hostToken);
        host.setIsHost(true);
        host.setIsReady(true);
        playerRepository.save(host);

        return buildRoomResponse(room, hostToken, true);
    }

    @Transactional
    public RoomResponse joinRoom(JoinRoomRequest request) {
        Room room = roomRepository.findByRoomCode(request.getRoomCode())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + request.getRoomCode()));

        if (room.getRoomStatus() != Room.RoomStatus.WAITING) {
            throw new IllegalStateException("Room is not accepting new players");
        }

        long currentPlayers = playerRepository.countByRoomId(room.getId());
        if (currentPlayers >= room.getMaxPlayers()) {
            throw new IllegalStateException("Room is full");
        }

        String playerToken = UUID.randomUUID().toString();
        Player player = new Player();
        player.setUsername(request.getUsername());
        player.setRoom(room);
        player.setPlayerToken(playerToken);
        player.setIsHost(false);
        player.setIsReady(false);
        playerRepository.save(player);

        return buildRoomResponse(room, playerToken, false);
    }

    public RoomResponse getRoomByCode(String roomCode) {
        Room room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + roomCode));
        return buildRoomResponse(room, null, false);
    }

    public RoomResponse getRoomById(Long roomId) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + roomId));
        return buildRoomResponse(room, null, false);
    }

    @Transactional
    public void setPlayerReady(String playerToken, boolean ready) {
        Player player = playerRepository.findByPlayerToken(playerToken)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
        player.setIsReady(ready);
        playerRepository.save(player);
    }

    @Transactional
    public void leaveRoom(String playerToken) {
        playerRepository.findByPlayerToken(playerToken).ifPresent(player -> {
            player.setIsConnected(false);
            playerRepository.save(player);
        });
    }

    public List<PlayerResponse> getPlayers(Long roomId) {
        return playerRepository.findByRoomId(roomId).stream()
                .map(this::toPlayerResponse).collect(Collectors.toList());
    }

    public Room getRoomEntityByCode(String roomCode) {
        return roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + roomCode));
    }

    public Player getPlayerByToken(String token) {
        return playerRepository.findByPlayerToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Player not found"));
    }

    private RoomResponse buildRoomResponse(Room room, String playerToken, boolean isHost) {
        List<Player> players = playerRepository.findByRoomId(room.getId());
        String hostUsername = players.stream()
                .filter(p -> Boolean.TRUE.equals(p.getIsHost()))
                .map(Player::getUsername)
                .findFirst().orElse("Unknown");

        RoomResponse response = new RoomResponse();
        response.setId(room.getId());
        response.setRoomCode(room.getRoomCode());
        response.setRoomName(room.getRoomName());
        response.setHostUsername(hostUsername);
        response.setMaxPlayers(room.getMaxPlayers());
        response.setRoomStatus(room.getRoomStatus().name());
        response.setLanguage(room.getLanguage());
        response.setGameType(room.getGameType());
        response.setTotalMovies(room.getTotalMovies());
        response.setShuffleMode(room.getShuffleMode());
        response.setPlayers(players.stream().map(this::toPlayerResponse).collect(Collectors.toList()));
        response.setPlayerToken(playerToken);
        response.setIsHost(isHost);
        return response;
    }

    private PlayerResponse toPlayerResponse(Player p) {
        return new PlayerResponse(p.getId(), p.getUsername(), p.getIsHost(),
                p.getIsReady(), p.getIsConnected(), p.getCompletionStatus().name(), p.getScore());
    }

    private String generateRoomCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Random random = new Random();
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
            code = sb.toString();
        } while (roomRepository.existsByRoomCode(code));
        return code;
    }

    public long getTotalRooms() { return roomRepository.count(); }

    public long getActiveRooms() {
        return roomRepository.findAll().stream()
                .filter(r -> r.getRoomStatus() == Room.RoomStatus.WAITING || r.getRoomStatus() == Room.RoomStatus.PLAYING)
                .count();
    }
}
