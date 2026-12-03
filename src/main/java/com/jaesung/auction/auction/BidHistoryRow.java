package com.jaesung.auction.auction;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 입찰 내역 조회용: bids + 입찰자 이름(users 조인) */
@Getter
@Setter
@NoArgsConstructor
public class BidHistoryRow {
    private String bidderUsername;
    private int amount;
    private LocalDateTime createdAt;
}
