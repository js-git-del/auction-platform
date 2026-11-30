package com.jaesung.auction.auction;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** bids 테이블 한 행 */
@Getter
@Setter
@NoArgsConstructor
public class Bid {
    private Long id;
    private Long auctionId;
    private Long bidderId;
    private int amount;
    private LocalDateTime createdAt;
}
