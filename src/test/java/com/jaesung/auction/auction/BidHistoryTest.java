package com.jaesung.auction.auction;

import com.jaesung.auction.common.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BidHistoryTest {

    @Mock
    AuctionMapper auctionMapper;

    @Mock
    BidMapper bidMapper;

    @InjectMocks
    BidService bidService;

    @Test
    void 입찰_내역의_입찰자_이름은_마스킹되어_내려간다() {
        when(auctionMapper.findDetailById(1L)).thenReturn(new AuctionDetailRow());
        BidHistoryRow row = new BidHistoryRow();
        row.setBidderUsername("buyer1");
        row.setAmount(12_000);
        row.setCreatedAt(LocalDateTime.of(2026, 12, 2, 10, 0));
        when(bidMapper.findRecentByAuctionId(1L, 20)).thenReturn(List.of(row));

        List<BidHistoryResponse> result = bidService.recentBids(1L);

        assertThat(result).containsExactly(new BidHistoryResponse("b**", 12_000, LocalDateTime.of(2026, 12, 2, 10, 0)));
    }

    @Test
    void 없는_경매의_입찰_내역을_조회하면_예외가_난다() {
        when(auctionMapper.findDetailById(99L)).thenReturn(null);

        assertThatThrownBy(() -> bidService.recentBids(99L)).isInstanceOf(NotFoundException.class);
    }
}
