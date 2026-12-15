package com.tamilcinema.controller;

import com.tamilcinema.service.AuctionCategories;
import com.tamilcinema.service.AuctionService;
import com.tamilcinema.service.AuctionService.*;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auction")
public class AuctionController {

    private final AuctionService auctionService;
    private final SimpMessagingTemplate messagingTemplate;

    public AuctionController(AuctionService auctionService, SimpMessagingTemplate messagingTemplate) {
        this.auctionService = auctionService;
        this.messagingTemplate = messagingTemplate;
    }

    public static class BidRequest { public Long amount; }
    public static class SocialRequest { public String emoji; public String text; public String gif; }

    @GetMapping("/categories")
    public ResponseEntity<List<Map<String, Object>>> categories() {
        return ResponseEntity.ok(AuctionCategories.grouped());
    }

    @PostMapping("/create")
    public ResponseEntity<AuctionRoomResponse> create(@RequestBody CreateAuctionRequest req) {
        return ResponseEntity.ok(auctionService.createRoom(req));
    }

    @PostMapping("/join")
    public ResponseEntity<AuctionRoomResponse> join(@RequestBody JoinAuctionRequest req) {
        AuctionRoomResponse res = auctionService.joinRoom(req);
        broadcast(res.roomCode, auctionService.getState(res.roomCode));   // lobby updates for everyone
        return ResponseEntity.ok(res);
    }

    @PostMapping("/rejoin")
    public ResponseEntity<AuctionRoomResponse> rejoin(@RequestBody RejoinRequest req) {
        return ResponseEntity.ok(auctionService.rejoin(req));
    }

    @GetMapping("/{code}")
    public ResponseEntity<AuctionRoomResponse> getRoom(@PathVariable String code) {
        return ResponseEntity.ok(auctionService.getRoomByCode(code));
    }

    @GetMapping("/{code}/state")
    public ResponseEntity<AuctionStateDto> getState(@PathVariable String code) {
        return ResponseEntity.ok(auctionService.getState(code));
    }

    @PostMapping("/{code}/start")
    public ResponseEntity<AuctionStateDto> start(@PathVariable String code,
                                                 @RequestHeader("X-Auction-Token") String token) {
        AuctionStateDto state = auctionService.startAuction(code, token);
        broadcast(state.roomCode, state);
        return ResponseEntity.ok(state);
    }

    @PostMapping("/{code}/bid")
    public ResponseEntity<AuctionStateDto> bid(@PathVariable String code,
                                               @RequestHeader("X-Auction-Token") String token,
                                               @RequestBody BidRequest req) {
        AuctionStateDto state = auctionService.placeBid(code, token, req.amount);
        broadcast(state.roomCode, state);
        return ResponseEntity.ok(state);
    }

    @PostMapping("/{code}/pause")
    public ResponseEntity<AuctionStateDto> pause(@PathVariable String code,
                                                 @RequestHeader("X-Auction-Token") String token) {
        AuctionStateDto state = auctionService.togglePause(code, token);
        broadcast(state.roomCode, state);
        return ResponseEntity.ok(state);
    }

    @PostMapping("/{code}/next-level")
    public ResponseEntity<AuctionStateDto> nextLevel(@PathVariable String code,
                                                     @RequestHeader("X-Auction-Token") String token) {
        AuctionStateDto state = auctionService.startNextLevel(code, token);
        broadcast(state.roomCode, state);
        return ResponseEntity.ok(state);
    }

    @PostMapping("/{code}/react")
    public ResponseEntity<SocialMessage> react(@PathVariable String code,
                                               @RequestHeader("X-Auction-Token") String token,
                                               @RequestBody SocialRequest req) {
        SocialMessage m = auctionService.react(code, token, req.emoji);
        messagingTemplate.convertAndSend("/topic/auction/" + code.trim().toUpperCase() + "/social", m);
        return ResponseEntity.ok(m);
    }

    @PostMapping("/{code}/chat")
    public ResponseEntity<SocialMessage> chat(@PathVariable String code,
                                              @RequestHeader("X-Auction-Token") String token,
                                              @RequestBody SocialRequest req) {
        SocialMessage m = auctionService.chat(code, token, req.text, req.gif);
        messagingTemplate.convertAndSend("/topic/auction/" + code.trim().toUpperCase() + "/social", m);
        return ResponseEntity.ok(m);
    }

    @GetMapping("/{code}/chat")
    public ResponseEntity<List<SocialMessage>> chatHistory(@PathVariable String code,
                                                           @RequestHeader("X-Auction-Token") String token) {
        return ResponseEntity.ok(auctionService.recentChat(code, token));
    }

    /** The results of the auction (who bought what), at any time. format=csv (Excel) or format=text. */
    @GetMapping("/{code}/results")
    public ResponseEntity<byte[]> results(@PathVariable String code,
                                          @RequestHeader("X-Auction-Token") String token,
                                          @RequestParam(defaultValue = "csv") String format) {
        ResultFile f = auctionService.results(code, token, format);
        return ResponseEntity.ok()
                .header("Content-Type", f.contentType)
                .header("Content-Disposition", "attachment; filename=\"" + f.filename + "\"")
                .body(f.bytes);
    }

    private void broadcast(String roomCode, AuctionStateDto state) {
        messagingTemplate.convertAndSend("/topic/auction/" + roomCode, state);
    }
}
