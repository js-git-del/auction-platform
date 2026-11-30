package com.jaesung.auction.auction;

import java.time.LocalDateTime;

/** 입찰 성공 결과. 입찰자 이름은 마스킹된 값이다. */
public record BidResult(
        Long auctionId,
        int amount,
        String bidder,
        LocalDateTime bidAt
) {
}
