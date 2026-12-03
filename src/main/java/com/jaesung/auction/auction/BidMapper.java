package com.jaesung.auction.auction;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface BidMapper {

    void insert(Bid bid);

    /** 한 경매의 최근 입찰 내역. 최신순. */
    List<BidHistoryRow> findRecentByAuctionId(@Param("auctionId") Long auctionId, @Param("limit") int limit);
}
