package com.jaesung.auction.auction;

import com.jaesung.auction.auth.AuthUser;
import com.jaesung.auction.common.IdResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "경매", description = "경매 등록과 조회. 입찰은 WebSocket(STOMP)으로 한다")
@RestController
@RequestMapping("/api/auctions")
@RequiredArgsConstructor
public class AuctionController {

    private final AuctionService auctionService;
    private final BidService bidService;

    @Operation(summary = "경매 등록", description = "로그인 필요. 종료 시각이 시작 시각 이후이고 현재 이후여야 한다. 시작 시각이 이미 지났으면 바로 ONGOING")
    @PostMapping
    public ResponseEntity<IdResponse> create(@AuthenticationPrincipal AuthUser user,
                                             @Valid @RequestBody CreateAuctionRequest request) {
        Long id = auctionService.create(user.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(new IdResponse(id));
    }

    @Operation(summary = "경매 목록", description = "최신순. status로 필터링, size는 1~50")
    @GetMapping
    public List<AuctionSummaryResponse> list(@RequestParam(required = false) AuctionStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return auctionService.list(status, page, size);
    }

    @Operation(summary = "경매 상세", description = "최고 입찰자 이름은 첫 글자만 보이게 마스킹된다")
    @GetMapping("/{id}")
    public AuctionDetailResponse detail(@PathVariable Long id) {
        return auctionService.detail(id);
    }

    @Operation(summary = "입찰 내역", description = "최근 20건, 최신순. 입찰자 이름은 마스킹된다")
    @GetMapping("/{id}/bids")
    public List<BidHistoryResponse> bids(@PathVariable Long id) {
        return bidService.recentBids(id);
    }
}
