package com.jaesung.auction.auction;

import com.jaesung.auction.common.MaskingUtil;

import java.time.LocalDateTime;

/** 입찰 내역 한 줄. 입찰자 이름은 마스킹해서 내려준다. */
public record BidHistoryResponse(String bidder, int amount, LocalDateTime bidAt) {

    public static BidHistoryResponse from(BidHistoryRow r) {
        return new BidHistoryResponse(MaskingUtil.mask(r.getBidderUsername()), r.getAmount(), r.getCreatedAt());
    }
}
