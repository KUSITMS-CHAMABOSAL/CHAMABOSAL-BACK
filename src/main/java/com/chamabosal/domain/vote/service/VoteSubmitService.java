package com.chamabosal.domain.vote.service;

import com.chamabosal.domain.pot.entity.PotReason;
import com.chamabosal.domain.pot.service.PotService;
import com.chamabosal.domain.rice.entity.RiceReason;
import com.chamabosal.domain.rice.entity.RiceRefType;
import com.chamabosal.domain.rice.service.RiceService;
import com.chamabosal.domain.room.entity.Room;
import com.chamabosal.domain.room.entity.RoomMember;
import com.chamabosal.domain.room.repository.RoomMemberRepository;
import com.chamabosal.domain.room.repository.RoomRepository;
import com.chamabosal.domain.round.entity.Round;
import com.chamabosal.domain.round.entity.RoundParticipant;
import com.chamabosal.domain.round.repository.RoundParticipantRepository;
import com.chamabosal.domain.round.repository.RoundRepository;
import com.chamabosal.domain.vote.dto.request.VoteSubmitRequest;
import com.chamabosal.domain.vote.entity.VoteTargetType;
import com.chamabosal.domain.vote.dto.response.VoteSubmitResponse;
import com.chamabosal.domain.vote.entity.Vote;
import com.chamabosal.domain.vote.repository.VoteRepository;
import com.chamabosal.global.common.exception.BaseErrorCode;
import com.chamabosal.global.common.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 투표 제출 (VOTE-03). 방 행 락 안에서 명단·투표권·중복·대상을 확인하고 저장한 뒤,
 * 같은 트랜잭션에서 마감 확인(VOTE-04)까지 이어서 전원 투표 시 바로 마감한다.
 */
@Service
@RequiredArgsConstructor
public class VoteSubmitService {

    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoundRepository roundRepository;
    private final RoundParticipantRepository roundParticipantRepository;
    private final VoteRepository voteRepository;
    private final VoteCloseService voteCloseService;
    private final RiceService riceService;
    private final PotService potService;
    private final Clock clock;

    /**
     * MySQL 기본 격리 수준(REPEATABLE READ)은 트랜잭션의 첫 일반 조회 시점 스냅샷을 계속 읽어서,
     * 락을 잡은 뒤에 읽어도 그 전의 일반 조회(roomId 조회)가 이미 스냅샷을 고정해 버린다.
     * 락을 잡은 뒤의 조회가 그 시점의 커밋된 값을 보도록 READ COMMITTED로 읽는다 (InviteService.join과 같은 이유).
     * 마감은 받은 시각(receivedAt)으로 판단한다. 15:00 전에 받았으면 락을 기다리다 15:00을 넘겨도 받지만,
     * 그사이 이미 마감된 회차는 상태로 거부한다 (VOTE-03 11번).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VoteSubmitResponse submit(Long userId, Long roundId, VoteSubmitRequest request, LocalDateTime receivedAt) {
        validateRequest(request);

        // roomId만 먼저 구하고, 방 행 락을 잡은 뒤에야 회차와 현재 시각(마감 처리용)을 읽는다.
        Long roomId = roundRepository.findRoomIdByRoundId(roundId)
                .orElseThrow(() -> new BaseException(BaseErrorCode.ROUND_NOT_FOUND));
        Room room = roomRepository.findWithLockById(roomId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BaseException(BaseErrorCode.ROOM_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);
        // 현재 멤버는 한 번만 읽어 나 찾기와 공양미 인원 확인에 같이 쓴다. 같은 방 행 락 안이라 바뀌지 않는다.
        List<RoomMember> members = roomMemberRepository.findByRoom_IdAndLeftAtIsNull(roomId);
        RoomMember me = members.stream()
                .filter(member -> member.getUser() != null && userId.equals(member.getUser().getId()))
                .findFirst()
                .orElseThrow(() -> new BaseException(BaseErrorCode.NOT_ROOM_MEMBER));
        Round round = roundRepository.findById(roundId)
                .orElseThrow(() -> new BaseException(BaseErrorCode.ROUND_NOT_FOUND));
        // 15:00 마감 배치가 늦게 돌아 아직 VOTING으로 남아 있을 수 있어, 상태뿐 아니라 마감 시각도 같이 본다.
        if (!round.isVoting() || !receivedAt.isBefore(round.getVoteClosesAt())) {
            throw new BaseException(BaseErrorCode.VOTE_NOT_OPEN);
        }

        RoundParticipant myParticipant = roundParticipantRepository.findByRound_IdAndMember_Id(roundId, me.getId())
                .filter(participant -> !me.getJoinedAt().isAfter(round.getVoteStartedAt()))
                .orElseThrow(() -> new BaseException(BaseErrorCode.NOT_IN_VOTE_LIST));
        if (!myParticipant.isCanVote()) {
            throw new BaseException(BaseErrorCode.NO_VOTING_RIGHT);
        }
        if (voteRepository.existsByRound_IdAndVoterMember_Id(roundId, me.getId())) {
            throw new BaseException(BaseErrorCode.ALREADY_VOTED);
        }

        RoomMember target = resolveTarget(request, roundId, me.getId());
        Vote vote = voteRepository.save(Vote.create(round, me, target));
        int riceEarned = riceService.accrueForNew(room, me, members.size(), RiceReason.VOTE, RiceRefType.VOTE,
                vote.getId(), RiceService.VOTE_REWARD);
        int potEarned = potService.accrue(room, me, PotReason.VOTE, vote.getId(), riceEarned);

        boolean isClosed = voteCloseService.closeIfAllVoted(round, now);
        return new VoteSubmitResponse(riceEarned, potEarned, isClosed);
    }

    private void validateRequest(VoteSubmitRequest request) {
        boolean memberTargetMissing = request.targetType() == VoteTargetType.MEMBER && request.targetMemberId() == null;
        boolean allBosalHasTarget = request.targetType() == VoteTargetType.ALL_BOSAL && request.targetMemberId() != null;
        if (memberTargetMissing || allBosalHasTarget) {
            throw BaseException.withField(BaseErrorCode.INVALID_REQUEST,
                    "targetType이 MEMBER면 targetMemberId가 필요하고, ALL_BOSAL이면 보낼 수 없어요.", "targetMemberId");
        }
    }

    /** ALL_BOSAL이면 대상이 없다. MEMBER면 본인이 아니고, 명단의 선택 가능한 후보여야 한다. */
    private RoomMember resolveTarget(VoteSubmitRequest request, Long roundId, Long voterMemberId) {
        if (request.targetType() == VoteTargetType.ALL_BOSAL) {
            return null;
        }
        if (request.targetMemberId().equals(voterMemberId)) {
            throw new BaseException(BaseErrorCode.SELF_VOTE_NOT_ALLOWED);
        }
        RoundParticipant targetParticipant = roundParticipantRepository
                .findByRound_IdAndMember_Id(roundId, request.targetMemberId())
                .orElseThrow(() -> new BaseException(BaseErrorCode.INVALID_VOTE_TARGET));
        if (!targetParticipant.isCandidate()) {
            throw new BaseException(BaseErrorCode.INVALID_VOTE_TARGET);
        }
        return targetParticipant.getMember();
    }
}
