package com.tamilcinema.config;

import com.tamilcinema.service.AuctionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the auction clock: closes lots when the timer ends and moves to the next one. */
@Configuration
@EnableScheduling
public class AuctionScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuctionScheduler.class);

    private final AuctionService auctionService;
    private final SimpMessagingTemplate messagingTemplate;

    public AuctionScheduler(AuctionService auctionService, SimpMessagingTemplate messagingTemplate) {
        this.auctionService = auctionService;
        this.messagingTemplate = messagingTemplate;
    }

    @Scheduled(fixedDelay = 500)
    public void tick() {
        for (String code : auctionService.activeRoomCodes()) {
            try {
                if (!auctionService.isDue(code)) continue;   // no database work while nothing is due
                auctionService.tick(code).ifPresent(state ->
                        messagingTemplate.convertAndSend("/topic/auction/" + code, state));
            } catch (Exception e) {
                log.error("Auction tick failed for room {}", code, e);
            }
        }
    }
}
