package com.jaesung.auction.auction;

/** 경매 종료 알림. /topic/auctions/{id}/status 로 방송한다. 입찰이 없었으면 winner는 null. */
public record AuctionEnded(
        Long auctionId,
        String status,
        int finalPrice,
        String winner
) {
}
