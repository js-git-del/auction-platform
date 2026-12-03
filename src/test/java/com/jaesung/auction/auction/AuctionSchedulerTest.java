package com.jaesung.auction.auction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuctionSchedulerTest {

    @Mock
    AuctionMapper auctionMapper;

    @Mock
    SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    AuctionScheduler scheduler;

    @Test
    void 시작_처리_후_종료_처리_순서로_호출한다() {
        scheduler.updateStatuses();

        InOrder order = inOrder(auctionMapper);
        order.verify(auctionMapper).startDueAuctions(any(LocalDateTime.class));
        order.verify(auctionMapper).findIdsToEnd(any(LocalDateTime.class));
        order.verify(auctionMapper).endDueAuctions(any(LocalDateTime.class));
    }

    @Test
    void 종료된_경매는_최종가와_마스킹된_낙찰자를_방송한다() {
        when(auctionMapper.findIdsToEnd(any(LocalDateTime.class))).thenReturn(List.of(7L));
        AuctionDetailRow row = new AuctionDetailRow();
        row.setId(7L);
        row.setStatus(AuctionStatus.ENDED);
        row.setCurrentPrice(25_000);
        row.setHighestBidderUsername("buyer1");
        when(auctionMapper.findDetailById(7L)).thenReturn(row);

        scheduler.updateStatuses();

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/auctions/7/status"), payload.capture());
        assertThat(payload.getValue()).isEqualTo(new AuctionEnded(7L, "ENDED", 25_000, "b**"));
    }

    @Test
    void 종료할_경매가_없으면_방송하지_않는다() {
        scheduler.updateStatuses();

        verify(messagingTemplate, never()).convertAndSend(any(String.class), any(Object.class));
    }
}
