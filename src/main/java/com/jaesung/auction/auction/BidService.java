package com.jaesung.auction.auction;

import com.jaesung.auction.common.MaskingUtil;
import com.jaesung.auction.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BidService {

    private final AuctionMapper auctionMapper;
    private final BidMapper bidMapper;

    /**
     * 입찰한다. 성공하면 입찰 내역을 남기고 결과를 돌려주고, 규칙에 맞지 않으면 예외를 던진다.
     * 갱신과 내역 저장은 한 트랜잭션이라 둘 중 하나만 반영되는 일이 없다.
     */
    @Transactional
    public BidResult placeBid(Long auctionId, Long bidderId, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("입찰 금액은 1원 이상이어야 합니다.");
        }
        LocalDateTime now = LocalDateTime.now();

        int updated = auctionMapper.updateIfBiddable(auctionId, bidderId, amount, now);
        if (updated == 0) {
            throw reasonForRejection(auctionId, bidderId, now);
        }

        Bid bid = new Bid();
        bid.setAuctionId(auctionId);
        bid.setBidderId(bidderId);
        bid.setAmount(amount);
        bidMapper.insert(bid);

        // 아직 커밋 전이라 이 경매 행은 우리가 잠그고 있다. 방금 반영한 값이 그대로 읽힌다.
        AuctionDetailRow row = auctionMapper.findDetailById(auctionId);
        return new BidResult(auctionId, amount, MaskingUtil.mask(row.getHighestBidderUsername()), now);
    }

    /** 한 경매의 최근 입찰 내역(최신순, 최대 20건). 입찰자 이름은 마스킹된다. */
    @Transactional(readOnly = true)
    public List<BidHistoryResponse> recentBids(Long auctionId) {
        if (auctionMapper.findDetailById(auctionId) == null) {
            throw new NotFoundException("경매를 찾을 수 없습니다.");
        }
        return bidMapper.findRecentByAuctionId(auctionId, 20).stream()
                .map(BidHistoryResponse::from)
                .toList();
    }

    /** 갱신이 0건이었던 이유를 사용자에게 알려줄 메시지로 바꾼다. */
    private RuntimeException reasonForRejection(Long auctionId, Long bidderId, LocalDateTime now) {
        AuctionDetailRow row = auctionMapper.findDetailById(auctionId);
        if (row == null) {
            return new NotFoundException("경매를 찾을 수 없습니다.");
        }
        if (row.getStatus() != AuctionStatus.ONGOING || !row.getEndAt().isAfter(now)) {
            return new BidRejectedException("진행 중인 경매가 아닙니다.");
        }
        if (row.getSellerId().equals(bidderId)) {
            return new BidRejectedException("본인 경매에는 입찰할 수 없습니다.");
        }
        if (bidderId.equals(row.getHighestBidderId())) {
            return new BidRejectedException("이미 최고 입찰자입니다.");
        }
        int minimum = row.getHighestBidderId() == null
                ? row.getStartPrice()
                : row.getCurrentPrice() + row.getBidUnit();
        return new BidRejectedException("최소 입찰 금액은 " + minimum + "원입니다.");
    }
}
