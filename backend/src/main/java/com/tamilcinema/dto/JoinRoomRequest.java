package com.tamilcinema.dto;

import jakarta.validation.constraints.NotBlank;

public class JoinRoomRequest {
    @NotBlank private String username;
    @NotBlank private String roomCode;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
}
