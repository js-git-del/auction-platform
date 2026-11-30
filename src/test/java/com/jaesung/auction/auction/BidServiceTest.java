package com.jaesung.auction.auction;

import com.jaesung.auction.common.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** DB 없이 입찰 규칙과 거절 메시지를 검증한다. (실제 동시성은 BidConcurrencyTest) */
@ExtendWith(MockitoExtension.class)
class BidServiceTest {

    @Mock
    AuctionMapper auctionMapper;

    @Mock
    BidMapper bidMapper;

    @InjectMocks
    BidService bidService;

    private AuctionDetailRow row(AuctionStatus status, Long sellerId, int startPrice, int bidUnit,
                                 int currentPrice, Long highestBidderId, LocalDateTime endAt) {
        AuctionDetailRow r = new AuctionDetailRow();
        r.setId(1L);
        r.setSellerId(sellerId);
        r.setStatus(status);
        r.setStartPrice(startPrice);
        r.setBidUnit(bidUnit);
        r.setCurrentPrice(currentPrice);
        r.setHighestBidderId(highestBidderId);
        r.setEndAt(endAt);
        return r;
    }

    @Test
    void 입찰에_성공하면_내역을_저장하고_마스킹된_이름을_돌려준다() {
        when(auctionMapper.updateIfBiddable(eq(1L), eq(2L), eq(11_000), any())).thenReturn(1);
        AuctionDetailRow after = row(AuctionStatus.ONGOING, 9L, 10_000, 1_000, 11_000, 2L,
                LocalDateTime.now().plusHours(1));
        after.setHighestBidderUsername("buyer1");
        when(auctionMapper.findDetailById(1L)).thenReturn(after);

        BidResult result = bidService.placeBid(1L, 2L, 11_000);

        assertThat(result.amount()).isEqualTo(11_000);
        assertThat(result.bidder()).isEqualTo("b**");
        verify(bidMapper).insert(any(Bid.class));
    }

    @Test
    void 금액이_0_이하이면_DB를_건드리지_않고_거부한다() {
        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 0))
                .isInstanceOf(IllegalArgumentException.class);
        verify(auctionMapper, never()).updateIfBiddable(any(), any(), eq(0), any());
    }

    @Test
    void 없는_경매면_NotFound() {
        when(auctionMapper.findDetailById(1L)).thenReturn(null);

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 11_000))
                .isInstanceOf(NotFoundException.class);
        verify(bidMapper, never()).insert(any());
    }

    @Test
    void 종료된_경매면_진행_중이_아니라고_알려준다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ENDED, 9L, 10_000, 1_000, 10_000, null, LocalDateTime.now().minusMinutes(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 11_000))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("진행 중");
        verify(bidMapper, never()).insert(any());
    }

    @Test
    void 상태가_ONGOING이어도_종료_시각이_지났으면_거부한다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ONGOING, 9L, 10_000, 1_000, 10_000, null, LocalDateTime.now().minusSeconds(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 11_000))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("진행 중");
    }

    @Test
    void 판매자는_입찰할_수_없다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ONGOING, 2L, 10_000, 1_000, 10_000, null, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 11_000))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("본인");
    }

    @Test
    void 이미_최고_입찰자면_거부한다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ONGOING, 9L, 10_000, 1_000, 11_000, 2L, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 15_000))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("최고 입찰자");
    }

    @Test
    void 첫_입찰은_시작가_미만이면_거부하고_최소금액을_알려준다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ONGOING, 9L, 10_000, 1_000, 10_000, null, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 5_000))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("10000");
    }

    @Test
    void 이후_입찰은_현재가_더하기_입찰단위_미만이면_거부한다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(
                row(AuctionStatus.ONGOING, 9L, 10_000, 1_000, 15_000, 3L, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> bidService.placeBid(1L, 2L, 15_500))
                .isInstanceOf(BidRejectedException.class)
                .hasMessageContaining("16000");
    }
}
