package com.jaesung.auction.auction;

/** 클라이언트가 /app/auctions/{id}/bid 로 보내는 입찰 요청 */
public record BidMessage(int amount) {
}
