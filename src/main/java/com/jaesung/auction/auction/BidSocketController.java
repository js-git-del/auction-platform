package com.jaesung.auction.auction;

import com.jaesung.auction.auth.AuthUser;
import com.jaesung.auction.common.ErrorResponse;
import com.jaesung.auction.common.NotFoundException;
import com.jaesung.auction.websocket.StompUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * 실시간 입찰 창구.
 *   보내기 : SEND /app/auctions/{id}/bid   {"amount": 11000}
 *   성공   : 해당 경매 구독자 전원에게 /topic/auctions/{id} 로 BidResult 전송
 *   실패   : 보낸 사람에게만 /user/queue/errors 로 ErrorResponse 전송
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class BidSocketController {

    private final BidService bidService;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/auctions/{auctionId}/bid")
    public void bid(@DestinationVariable Long auctionId, @Payload BidMessage message, Principal principal) {
        AuthUser user = ((StompUser) principal).user();

        // placeBid가 끝나면 트랜잭션이 커밋된 뒤다. 저장이 확정된 입찰만 방송된다.
        BidResult result = bidService.placeBid(auctionId, user.id(), message.amount());
        messagingTemplate.convertAndSend("/topic/auctions/" + auctionId, result);
    }

    @MessageExceptionHandler(BidRejectedException.class)
    @SendToUser("/queue/errors")
    public ErrorResponse rejected(BidRejectedException e) {
        return new ErrorResponse("BID_REJECTED", e.getMessage());
    }

    @MessageExceptionHandler(NotFoundException.class)
    @SendToUser("/queue/errors")
    public ErrorResponse notFound(NotFoundException e) {
        return new ErrorResponse("NOT_FOUND", e.getMessage());
    }

    @MessageExceptionHandler(IllegalArgumentException.class)
    @SendToUser("/queue/errors")
    public ErrorResponse badRequest(IllegalArgumentException e) {
        return new ErrorResponse("BAD_REQUEST", e.getMessage());
    }

    /** 예상 못 한 오류는 내용을 숨기고 서버 로그에만 남긴다. */
    @MessageExceptionHandler(Exception.class)
    @SendToUser("/queue/errors")
    public ErrorResponse unexpected(Exception e) {
        log.error("입찰 처리 중 예상치 못한 오류", e);
        return new ErrorResponse("INTERNAL_ERROR", "처리 중 오류가 발생했습니다.");
    }
}
