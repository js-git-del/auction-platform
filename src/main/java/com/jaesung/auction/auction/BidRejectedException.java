package com.jaesung.auction.auction;

/** 입찰 규칙에 맞지 않아 거절된 경우 (금액 부족, 종료된 경매 등) */
public class BidRejectedException extends RuntimeException {
    public BidRejectedException(String message) {
        super(message);
    }
}
