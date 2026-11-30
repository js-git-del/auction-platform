package com.jaesung.auction.auction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 DB(개발용 컨테이너)에 붙어서 동시 입찰을 검증한다. DB 컨테이너가 떠 있어야 한다.
 * 테스트가 만든 사용자/경매/입찰은 끝나면 지운다.
 */
@SpringBootTest
class BidConcurrencyTest {

    private static final int BIDDERS = 20;

    @Autowired
    BidService bidService;

    @Autowired
    DataSource dataSource;

    private Long sellerId;
    private final List<Long> bidderIds = new ArrayList<>();
    private Long auctionId;

    @BeforeEach
    void setUp() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        sellerId = insertUser("t_seller_" + suffix);
        for (int i = 0; i < BIDDERS; i++) {
            bidderIds.add(insertUser("t_bidder_" + i + "_" + suffix));
        }
        auctionId = insertOngoingAuction(sellerId);
    }

    @AfterEach
    void cleanUp() throws Exception {
        execute("DELETE FROM bids WHERE auction_id = ?", auctionId);
        execute("DELETE FROM auctions WHERE id = ?", auctionId);
        for (Long id : bidderIds) {
            execute("DELETE FROM users WHERE id = ?", id);
        }
        execute("DELETE FROM users WHERE id = ?", sellerId);
    }

    @Test
    void 같은_금액으로_동시에_입찰하면_한_명만_성공한다() throws Exception {
        int[] amounts = new int[BIDDERS];
        java.util.Arrays.fill(amounts, 11_000);

        int[] counts = bidAllAtOnce(amounts);

        assertThat(counts[0]).isEqualTo(1);
        assertThat(counts[1]).isEqualTo(BIDDERS - 1);
        assertThat(countBids()).isEqualTo(1);
        assertThat(currentPrice()).isEqualTo(11_000);
    }

    @Test
    void 서로_다른_금액으로_동시에_입찰해도_정합성이_깨지지_않는다() throws Exception {
        int[] amounts = new int[BIDDERS];
        for (int i = 0; i < BIDDERS; i++) {
            amounts[i] = 11_000 + i * 1_000;   // 11,000 ~ 30,000
        }

        int[] counts = bidAllAtOnce(amounts);

        assertThat(counts[0] + counts[1]).isEqualTo(BIDDERS);
        // 최고가(30,000)는 언제 들어와도 유효하므로 반드시 최종가가 된다.
        assertThat(currentPrice()).isEqualTo(30_000);
        // 성공한 입찰 수만큼만 내역이 남고, 내역 금액은 항상 올라가기만 한다.
        List<int[]> bids = bidsInOrder();   // {amount, bidderId}
        assertThat(bids).hasSize(counts[0]);
        for (int i = 1; i < bids.size(); i++) {
            assertThat(bids.get(i)[0]).isGreaterThan(bids.get(i - 1)[0]);
        }
        // 마지막 입찰 = 현재가 = 최고 입찰자
        int[] last = bids.get(bids.size() - 1);
        assertThat(last[0]).isEqualTo(currentPrice());
        assertThat((long) last[1]).isEqualTo(highestBidderId());
    }

    /** 모든 입찰자가 동시에 출발하도록 맞춰서 입찰한다. {성공 수, 거절 수}를 돌려준다. */
    private int[] bidAllAtOnce(int[] amounts) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(BIDDERS);
        CountDownLatch ready = new CountDownLatch(BIDDERS);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < BIDDERS; i++) {
            Long bidderId = bidderIds.get(i);
            int amount = amounts[i];
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    bidService.placeBid(auctionId, bidderId, amount);
                    success.incrementAndGet();
                } catch (BidRejectedException e) {
                    rejected.incrementAndGet();
                }
                return null;
            }));
        }

        ready.await();
        go.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);   // 거절 외의 예외(데드락 등)는 여기서 터져 테스트가 실패한다
        }
        pool.shutdown();
        return new int[]{success.get(), rejected.get()};
    }

    // ---------- JDBC 헬퍼 ----------

    private Long insertUser(String username) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO users (username, email, password_hash) VALUES (?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, username + "@test.local");
            ps.setString(3, "x");
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private Long insertOngoingAuction(Long seller) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO auctions (seller_id, title, start_price, bid_unit, current_price, status, start_at, end_at) "
                             + "VALUES (?, 'concurrency-test', 10000, 1000, 10000, 'ONGOING', ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, seller);
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now().minusMinutes(1)));
            ps.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now().plusHours(1)));
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private void execute(String sql, Long id) throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private int countBids() throws SQLException {
        return bidsInOrder().size();
    }

    private List<int[]> bidsInOrder() throws SQLException {
        List<int[]> result = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT amount, bidder_id FROM bids WHERE auction_id = ? ORDER BY id")) {
            ps.setLong(1, auctionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new int[]{rs.getInt(1), (int) rs.getLong(2)});
                }
            }
        }
        return result;
    }

    private int currentPrice() throws SQLException {
        return queryAuction("current_price");
    }

    private long highestBidderId() throws SQLException {
        return queryAuction("highest_bidder_id");
    }

    private int queryAuction(String column) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT " + column + " FROM auctions WHERE id = ?")) {
            ps.setLong(1, auctionId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
