package com.jaesung.auction.auction;

import com.jaesung.auction.common.MaskingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** 시각이 된 경매의 상태를 주기적으로 전환하고, 종료된 경매는 구독자에게 알린다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionScheduler {

    private final AuctionMapper auctionMapper;
    private final SimpMessagingTemplate messagingTemplate;

    @Scheduled(fixedDelay = 1000)
    public void updateStatuses() {
        LocalDateTime now = LocalDateTime.now();

        // 시작과 종료가 모두 지난 경매도 SCHEDULED -> ONGOING -> ENDED 순서로 한 번에 처리된다.
        int started = auctionMapper.startDueAuctions(now);
        List<Long> dueIds = auctionMapper.findIdsToEnd(now);   // UPDATE 전에 대상을 확보한다
        int ended = auctionMapper.endDueAuctions(now);

        if (started > 0 || ended > 0) {
            log.info("경매 상태 전환: 시작 {}건, 종료 {}건", started, ended);
        }
        for (Long id : dueIds) {
            broadcastEnded(id);
        }
    }

    /** 종료가 확정된 뒤의 최종가·낙찰자를 /topic/auctions/{id}/status 로 보낸다. 실패해도 스케줄러는 계속 돈다. */
    private void broadcastEnded(Long auctionId) {
        try {
            AuctionDetailRow row = auctionMapper.findDetailById(auctionId);
            if (row == null || row.getStatus() != AuctionStatus.ENDED) {
                return;
            }
            messagingTemplate.convertAndSend("/topic/auctions/" + auctionId + "/status",
                    new AuctionEnded(auctionId, row.getStatus().name(), row.getCurrentPrice(),
                            MaskingUtil.mask(row.getHighestBidderUsername())));
        } catch (Exception e) {
            log.warn("경매 종료 알림 실패: auctionId={}", auctionId, e);
        }
    }
}
