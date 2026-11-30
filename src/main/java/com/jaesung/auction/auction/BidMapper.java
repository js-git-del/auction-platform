package com.jaesung.auction.auction;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BidMapper {

    void insert(Bid bid);
}
