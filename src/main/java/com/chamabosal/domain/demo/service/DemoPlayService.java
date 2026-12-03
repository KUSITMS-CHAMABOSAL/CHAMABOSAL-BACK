package com.chamabosal.domain.demo.service;

import com.chamabosal.domain.room.entity.RoomMember;
import com.chamabosal.domain.room.repository.RoomMemberRepository;
import com.chamabosal.domain.round.entity.Round;
import com.chamabosal.domain.round.entity.RoundParticipant;
import com.chamabosal.domain.round.repository.RoundParticipantRepository;
import com.chamabosal.domain.vote.entity.Vote;
import com.chamabosal.domain.vote.repository.VoteRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시연 방에서만 시간 조건을 건너뛰는 자동 처리 (DEMO-02). 시연 설정이 꺼져 있거나 시연 방이 아니면 아무것도 하지 않아
 * 일반 방의 동작은 그대로다. 인증 등록·투표 시작이 방 행 락을 잡은 트랜잭션 안에서 부른다.
 */
@Service
@RequiredArgsConstructor
public class DemoPlayService {

    private final DemoSettings demoSettings;
    private final RoomMemberRepository roomMemberRepository;
    private final RoundParticipantRepository roundParticipantRepository;
    private final VoteRepository voteRepository;

    /**
     * DEMO-02 2번: 시연 방에서 시연 계정이 인증해 있으면 전원 인증이 아니어도 지금 투표를 시작한다.
     * 인증하지 않은 첫째는 03:00 배치처럼 투표권 없는 `인증 안 함` 후보가 된다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean shouldStartVote(Round round, List<RoomMember> members, Set<Long> certifiedMemberIds) {
        return demoSettings.isEnabled()
                && members.stream().anyMatch(member -> certifiedMemberIds.contains(member.getId())
                        && demoSettings.isDemoAccount(member.getUser().getId()))
                && isDemoRoom(round.getRoom().getId());
    }

    /**
     * DEMO-02 3번: 투표가 시작되면 둘째 → 막내, 막내 → 모두 보살 표를 넣는다. 첫째는 투표권이 없다. 시연 계정이 누구를 골라도
     * 막내가 2표이거나 1:1 동점이고, 동점이면 리셋 때 넣은 아쉬워요 수로 막내가 지목된다 (4번). 투표 보상은 주지 않는다 (6번).
     * 시연 계정에게 투표권이 없으면(03:00 배치로 시작) 넣지 않는다. 가짜 팀원 표만으로는 제출 때만 도는 조기 마감이 없어
     * 15:00까지 투표 중으로 남기 때문이다 (7번). 일반 방은 방금 저장한 명단으로 시연 계정이 있는지만 보고 바로 끝낸다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void onVoteStarted(Round round) {
        if (!demoSettings.isEnabled()) {
            return;
        }
        List<RoomMember> voters = roundParticipantRepository.findByRound_Id(round.getId()).stream()
                .filter(RoundParticipant::isCanVote)
                .map(RoundParticipant::getMember)
                .toList();
        if (voters.stream().noneMatch(member -> demoSettings.isDemoAccount(member.getUser().getId()))) {
            return;
        }
        Map<DemoFakeMember, RoomMember> fakes = findFakeMembers(round.getRoom().getId());
        RoomMember youngest = fakes.get(DemoFakeMember.C);
        if (youngest == null) {
            return;
        }
        Set<Long> voterIds = voters.stream().map(RoomMember::getId).collect(Collectors.toSet());
        fakes.forEach((fake, member) -> {
            if (fake != DemoFakeMember.A && voterIds.contains(member.getId())) {
                voteRepository.save(Vote.create(round, member, fake == DemoFakeMember.C ? null : youngest));
            }
        });
    }

    private boolean isDemoRoom(Long roomId) {
        return roomMemberRepository.existsByRoom_IdAndLeftAtIsNullAndUser_TossAnonKeyStartingWith(
                roomId, DemoSettings.FAKE_KEY_PREFIX);
    }

    private Map<DemoFakeMember, RoomMember> findFakeMembers(Long roomId) {
        Map<DemoFakeMember, RoomMember> fakes = new EnumMap<>(DemoFakeMember.class);
        for (RoomMember member : roomMemberRepository.findByRoom_IdAndLeftAtIsNull(roomId)) {
            DemoFakeMember.fromTossAnonKey(member.getUser().getTossAnonKey())
                    .ifPresent(fake -> fakes.put(fake, member));
        }
        return fakes;
    }
}
