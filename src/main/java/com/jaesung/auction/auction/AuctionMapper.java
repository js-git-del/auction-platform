package com.jaesung.auction.auction;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AuctionMapper {

    void insert(Auction auction);

    /** status가 null이면 전체 조회. 최신순. */
    List<Auction> findAll(@Param("status") AuctionStatus status,
                          @Param("size") int size,
                          @Param("offset") int offset);

    AuctionDetailRow findDetailById(Long id);

    /**
     * 입찰 조건을 모두 만족할 때만 현재가와 최고 입찰자를 갱신한다. 바뀐 행 수(0 또는 1)를 돌려준다.
     * 조건 확인과 갱신이 SQL 한 문장이라, 동시에 들어와도 DB 행 잠금으로 한 건씩 처리된다.
     */
    int updateIfBiddable(@Param("id") Long id,
                         @Param("bidderId") Long bidderId,
                         @Param("amount") int amount,
                         @Param("now") LocalDateTime now);

    /** 시작 시각이 지난 SCHEDULED 경매를 ONGOING으로 바꾸고, 바뀐 행 수를 돌려준다. */
    int startDueAuctions(@Param("now") LocalDateTime now);

    /** 종료 시각이 지난 ONGOING 경매의 id 목록. 종료 알림 대상을 구할 때 쓴다. */
    List<Long> findIdsToEnd(@Param("now") LocalDateTime now);

    /** 종료 시각이 지난 ONGOING 경매를 ENDED로 바꾸고, 바뀐 행 수를 돌려준다. */
    int endDueAuctions(@Param("now") LocalDateTime now);
}
