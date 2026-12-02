package com.chamabosal.domain.rice.service;

import com.chamabosal.domain.rice.entity.RiceHistory;
import com.chamabosal.domain.rice.entity.RiceReason;
import com.chamabosal.domain.rice.entity.RiceRefType;
import com.chamabosal.domain.rice.repository.RiceHistoryRepository;
import com.chamabosal.domain.room.entity.Room;
import com.chamabosal.domain.room.entity.RoomMember;
import com.chamabosal.domain.room.repository.RoomMemberRepository;
import com.chamabosal.domain.user.entity.User;
import com.chamabosal.global.common.exception.BaseErrorCode;
import com.chamabosal.global.common.exception.BaseException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인 공양미 적립·회수·나가기 차감 (RICE-01, RICE-02, RICE-03). 방 행 락을 잡은 트랜잭션 안에서 부른다.
 * 같은 사유·원인으로는 한 번만 기록하고, 동시에 들어오면 UNIQUE 제약이 막는다.
 */
@Service
@RequiredArgsConstructor
public class RiceService {

    public static final int CERTIFICATION_REWARD = 10;
    public static final int VOTE_REWARD = 5;
    public static final int REACTION_REWARD = 1;
    private static final int MIN_MEMBERS = 2;

    private final RiceHistoryRepository riceHistoryRepository;
    private final RoomMemberRepository roomMemberRepository;

    /** 방 인원이 2명 이상일 때만 적립한다 (RICE-01 1번). 적립한 석, 적립하지 않았으면 0. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int accrue(Room room, RoomMember member, RiceReason reason, RiceRefType refType, Long refId, int amount) {
        if (!isAccruing(room.getId())) {
            return 0;
        }
        Long userId = member.getUser().getId();
        if (riceHistoryRepository.existsByUser_IdAndReasonAndRefTypeAndRefId(userId, reason, refType, refId)) {
            return 0;
        }
        riceHistoryRepository.save(RiceHistory.create(member.getUser(), room, amount, reason, refType, refId));
        return amount;
    }

    /**
     * 같은 트랜잭션에서 방금 만든 기록(refId)에 적립한다. 그 기록으로 받은 공양미가 있을 수 없어 중복 확인을 건너뛴다.
     * 방 인원은 호출하는 쪽이 같은 방 행 락 안에서 이미 읽은 현재 멤버 수다. 중복 저장은 여전히 UNIQUE 제약이 막는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int accrueForNew(Room room, RoomMember member, int memberCount, RiceReason reason, RiceRefType refType,
                            Long refId, int amount) {
        if (memberCount < MIN_MEMBERS) {
            return 0;
        }
        riceHistoryRepository.save(RiceHistory.create(member.getUser(), room, amount, reason, refType, refId));
        return amount;
    }

    /**
     * 그 인증으로 지급한 만큼 회수한다. 지급 기록이 없거나 이미 회수했으면 0 (RICE-02 1·6번).
     * 잔액이 0석 아래로 내려가지 않게 줄이고, 이미 0석 이하면 회수하지 않는다 (RICE-02 5번, Q-87).
     * 사용자 전체 잔액을 읽으므로, 같은 사람의 구매·나가기와 겹치지 않게 사용자 행 락을 잡은 트랜잭션에서 부른다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int recallCertification(RoomMember member, Long certificationId) {
        Long userId = member.getUser().getId();
        return riceHistoryRepository.findByUser_IdAndReasonAndRefTypeAndRefId(
                        userId, RiceReason.CERTIFICATION, RiceRefType.CERTIFICATION, certificationId)
                .filter(paid -> !riceHistoryRepository.existsByUser_IdAndReasonAndRefTypeAndRefId(
                        userId, RiceReason.RECALL, RiceRefType.CERTIFICATION, certificationId))
                .map(paid -> {
                    int amount = (int) Math.min(paid.getDelta(), Math.max(0, riceHistoryRepository.sumDeltaByUserId(userId)));
                    if (amount <= 0) {
                        return 0;
                    }
                    riceHistoryRepository.save(RiceHistory.create(paid.getUser(), paid.getRoom(), -amount,
                            RiceReason.RECALL, RiceRefType.CERTIFICATION, certificationId));
                    return amount;
                })
                .orElse(0);
    }

    /**
     * 목표를 채우기 전에 나가면 이번에 들어온 뒤 그 방에서 모은 공양미를 뺀다 (RICE-03). 잔액이 0석 아래로 내려가지 않게 줄이고,
     * 이미 0석 이하면 빼지 않는다 (Q-88). 다시 들어오면 같은 멤버 행이라 원인 없이 기록한다 (RICE-03 7번).
     * 사용자 전체 잔액을 읽고 빼므로, 같은 사람이 두 방을 동시에 나가지 않게 사용자 행 락을 잡은 트랜잭션에서 부른다.
     * 다음 솥이 자동으로 시작돼도 한 솥을 한 번이라도 채운 방은 목표를 채운 방이라 빼지 않는다 (RICE-03 1번, Q-89). 뺀 석, 빼지 않았으면 0.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int deductOnLeave(Room room, RoomMember member) {
        int amount = leaveDeduction(room, member);
        if (amount <= 0) {
            return 0;
        }
        riceHistoryRepository.save(RiceHistory.create(member.getUser(), room, -amount, RiceReason.LEAVE, null, null));
        return amount;
    }

    /**
     * 지금 나가면 뺄 석 (RICE-03 1~3번). 나가기 확인 화면의 미리보기(6번)와 실제 차감이 같은 계산을 써서 숫자가 어긋나지 않는다.
     * 미리보기용 조회 진입점이라 락을 잡지 않는다. 실제 차감은 사용자 행 락 안에서 deductOnLeave가 같은 계산을 쓴다.
     */
    @Transactional(readOnly = true)
    public int calculateLeaveDeduction(Room room, RoomMember member) {
        return leaveDeduction(room, member);
    }

    private int leaveDeduction(Room room, RoomMember member) {
        if (room.getPotCompletedCount() > 0) {
            return 0;
        }
        Long userId = member.getUser().getId();
        long collected = riceHistoryRepository.sumRoomDeltaSince(userId, room.getId(), member.getJoinedAt());
        long balance = riceHistoryRepository.sumDeltaByUserId(userId);
        return (int) Math.max(0, Math.min(collected, balance));
    }

    /**
     * 잔액이 쓸 만큼 있으면 장부에 사용을 기록한다. 부족하면 STORE_001 (SHIELD-01 2번, 꾸미기 구매도 같은 code).
     * 사용자 전체 잔액을 읽고 빼므로 사용자 행 락을 잡은 트랜잭션에서 부른다. 구매는 방과 무관해 방을 남기지 않는다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void spend(User user, int amount, RiceRefType refType, Long refId) {
        spendEach(user, amount, refType, List.of(refId));
    }

    /**
     * 같은 가격의 여러 개를 한 번에 산다 (나발 심기 NABAL-03). 전체 금액을 한 번에 확인하고 원인마다 하나씩 기록한다.
     * spend와 같이 사용자 행 락을 잡은 트랜잭션에서 부른다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void spendEach(User user, int unitAmount, RiceRefType refType, List<Long> refIds) {
        if (riceHistoryRepository.sumDeltaByUserId(user.getId()) < (long) unitAmount * refIds.size()) {
            throw new BaseException(BaseErrorCode.RICE_NOT_ENOUGH);
        }
        refIds.forEach(refId -> riceHistoryRepository.save(
                RiceHistory.create(user, null, -unitAmount, RiceReason.PURCHASE, refType, refId)));
    }

    /** 방 인원이 2명 이상이면 공양미가 쌓인다 (RICE-01 1번). 목탁 수행이 필요한지도 이 기준으로 본다 (VOTE-05). */
    @Transactional(readOnly = true)
    public boolean isAccruing(Long roomId) {
        return roomMemberRepository.countByRoom_IdAndLeftAtIsNull(roomId) >= MIN_MEMBERS;
    }

    /** 화면 표시 잔액. 실제 잔액이 음수면 0석이다 (RICE-01-6). */
    @Transactional(readOnly = true)
    public int getDisplayBalance(Long userId) {
        return (int) Math.max(0, riceHistoryRepository.sumDeltaByUserId(userId));
    }
}
