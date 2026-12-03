package com.chamabosal.domain.demo.service;

import com.chamabosal.domain.certification.entity.Certification;
import com.chamabosal.domain.certification.entity.CertificationResult;
import com.chamabosal.domain.certification.photo.CertificationPhotoService;
import com.chamabosal.domain.certification.repository.CertificationRepository;
import com.chamabosal.domain.defense.repository.DefenseTicketRepository;
import com.chamabosal.domain.demo.dto.response.DemoResetResponse;
import com.chamabosal.domain.demo.service.DemoSettings.Slot;
import com.chamabosal.domain.nabal.entity.NabalLoss;
import com.chamabosal.domain.nabal.repository.NabalLossRepository;
import com.chamabosal.domain.reaction.entity.Reaction;
import com.chamabosal.domain.reaction.entity.ReactionType;
import com.chamabosal.domain.reaction.repository.ReactionRepository;
import com.chamabosal.domain.rice.entity.RiceHistory;
import com.chamabosal.domain.rice.entity.RiceReason;
import com.chamabosal.domain.rice.repository.RiceHistoryRepository;
import com.chamabosal.domain.room.entity.BosalColor;
import com.chamabosal.domain.room.entity.Room;
import com.chamabosal.domain.room.entity.RoomGoal;
import com.chamabosal.domain.room.entity.RoomMember;
import com.chamabosal.domain.room.repository.RoomMemberRepository;
import com.chamabosal.domain.room.repository.RoomRepository;
import com.chamabosal.domain.room.service.InviteTokenGenerator;
import com.chamabosal.domain.room.service.RoomService;
import com.chamabosal.domain.round.entity.Round;
import com.chamabosal.domain.round.entity.RoundParticipant;
import com.chamabosal.domain.round.entity.RoundResultType;
import com.chamabosal.domain.round.repository.RoundParticipantRepository;
import com.chamabosal.domain.round.repository.RoundRepository;
import com.chamabosal.domain.store.repository.UserItemRepository;
import com.chamabosal.domain.tap.entity.Tap;
import com.chamabosal.domain.tap.repository.TapRepository;
import com.chamabosal.domain.user.entity.User;
import com.chamabosal.domain.user.repository.UserRepository;
import com.chamabosal.domain.vote.entity.Vote;
import com.chamabosal.domain.vote.repository.VoteRepository;
import com.chamabosal.global.common.exception.BaseErrorCode;
import com.chamabosal.global.common.exception.BaseException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 시연 리셋 (DEMO-01). 시연 번호 하나의 시연 계정을 촬영 전 상태로 되돌리고 시연 방 2개를 새로 만든다.
 * 시연 계정 사용자 행 락으로 같은 시연 번호의 리셋을 하나씩 처리한다 (15번). 시연 번호마다 계정과 가짜 팀원이 달라 다른 번호는 건드리지 않는다.
 */
@Service
@RequiredArgsConstructor
public class DemoResetService {

    private static final int START_RICE = 200;
    private static final int MEMBER_LIMIT = 4;
    private static final int POT_GOAL = 300;
    private static final BosalColor DEMO_ACCOUNT_COLOR = BosalColor.YELLOW;

    private final DemoSettings demoSettings;
    private final RoomService roomService;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoundRepository roundRepository;
    private final RoundParticipantRepository roundParticipantRepository;
    private final CertificationRepository certificationRepository;
    private final VoteRepository voteRepository;
    private final TapRepository tapRepository;
    private final RiceHistoryRepository riceHistoryRepository;
    private final NabalLossRepository nabalLossRepository;
    private final UserItemRepository userItemRepository;
    private final DefenseTicketRepository defenseTicketRepository;
    private final ReactionRepository reactionRepository;
    private final CertificationPhotoService certificationPhotoService;
    private final InviteTokenGenerator inviteTokenGenerator;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /**
     * 사진 원본 복사는 S3 호출이라 트랜잭션 밖에서 먼저 하고(12번), 나머지는 한 트랜잭션에서 한다.
     * 트랜잭션이 실패하면 복사본이 남지만 연결된 인증이 없어 보이지 않는다.
     */
    public DemoResetResponse reset(String requestKey, int slotNumber) {
        demoSettings.checkAccess(requestKey);
        Slot slot = demoSettings.getSlot(slotNumber);
        Map<DemoFakeMember, String> photoKeys = new EnumMap<>(DemoFakeMember.class);
        for (DemoFakeMember fake : DemoFakeMember.values()) {
            if (fake.photoSourceKey() != null) {
                photoKeys.put(fake, certificationPhotoService.copyDemoPhoto(fake.photoSourceKey()));
            }
        }
        return transactionTemplate.execute(status -> resetLocked(slot, photoKeys));
    }

    private DemoResetResponse resetLocked(Slot slot, Map<DemoFakeMember, String> photoKeys) {
        Long userId = slot.userId();
        userRepository.findWithLockById(userId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BaseException(BaseErrorCode.DEMO_SLOT_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);

        deleteDemoRooms(userId, findOrCreateFakes(slot.number()), now);
        // 아래 일괄 삭제는 영속성 컨텍스트를 비워서, 그 뒤에 사용자와 가짜 팀원을 다시 읽는다. 사용자 행 락은 트랜잭션 끝까지 유지된다.
        riceHistoryRepository.deleteByUserId(userId);
        nabalLossRepository.deleteByUserId(userId);
        userItemRepository.deleteByUserId(userId);
        defenseTicketRepository.deleteByUserId(userId);
        Map<DemoFakeMember, User> fakes = findOrCreateFakes(slot.number());
        for (User fake : fakes.values()) {
            nabalLossRepository.deleteByUserId(fake.getId());
        }

        User user = userRepository.findById(userId).orElseThrow();
        riceHistoryRepository.save(RiceHistory.create(user, null, START_RICE, RiceReason.DEMO_RESET, null, null));

        MainRoom mainRoom = createMainRoom(fakes, photoKeys, now);
        Room moktakRoom = createMoktakRoom(user, slot, fakes, now);
        return DemoResetResponse.of(mainRoom.room().getId(), moktakRoom.getId(), mainRoom.inviteToken());
    }

    /**
     * 시연 계정이 참여 중인 방이 모두 시연 방일 때만 지운다. 일반 방이 하나라도 있으면 아무것도 바꾸지 않고 거부한다 (4번).
     * 시연 계정 방과 이 번호의 가짜 팀원이 있는 방을 함께 지운다. 시연 계정이 방 1에 들어오지 않은 채 다시 리셋해도 방 1이 남지 않는다 (5번).
     * [방 닫기](ROOM-09)와 같은 처리로 멤버 전원을 나가게 하고 방을 지운 뒤, 사진·한 줄·쓴 금액을 바로 지운다. 나가기 차감은 하지 않는다.
     */
    private void deleteDemoRooms(Long userId, Map<DemoFakeMember, User> fakes, LocalDateTime now) {
        List<Room> rooms = roomMemberRepository.findCurrentWithRoom(userId).stream()
                .map(RoomMember::getRoom)
                .toList();
        boolean hasRegularRoom = rooms.stream().anyMatch(room -> !roomMemberRepository
                .existsByRoom_IdAndUser_TossAnonKeyStartingWith(room.getId(), DemoSettings.FAKE_KEY_PREFIX));
        if (hasRegularRoom) {
            throw new BaseException(BaseErrorCode.DEMO_ACCOUNT_IN_REGULAR_ROOM);
        }
        Stream.concat(rooms.stream(), fakes.values().stream()
                        .flatMap(fake -> roomMemberRepository.findCurrentWithRoom(fake.getId()).stream())
                        .map(RoomMember::getRoom))
                .map(Room::getId)
                .distinct()
                .sorted()
                .forEach(roomId -> roomService.closeLocked(roomRepository.findWithLockById(roomId).orElseThrow(), now));
    }

    /** 가짜 팀원은 시연 번호마다 한 번 만들고 다시 쓴다 (8번). 토스 식별키 UNIQUE가 중복 생성을 막는다. */
    private Map<DemoFakeMember, User> findOrCreateFakes(int slotNumber) {
        Map<DemoFakeMember, User> fakes = new EnumMap<>(DemoFakeMember.class);
        for (DemoFakeMember fake : DemoFakeMember.values()) {
            String key = fake.tossAnonKey(slotNumber);
            fakes.put(fake, userRepository.findByTossAnonKey(key)
                    .orElseGet(() -> userRepository.save(User.create(key))));
        }
        return fakes;
    }

    /**
     * 시연 방 1: 막내가 방장이고 가짜 팀원 3명만 있다. 둘째·막내만 인증했고 막내 인증에 첫째·둘째의 아쉬워요가 있다 (10번).
     * 시연 계정은 막내의 초대 토큰으로 들어와 인증하면 첫째가 인증하지 않았어도 투표가 시작된다 (11번, DEMO-02 2번).
     * 첫째의 빠진 나발을 지난 날짜로 넣는다 (7번). 방 1에 들어온 첫 회차가 아니도록 지난 회차 시작 전에 입장시켜 첫째가 `인증 안 함` 후보가 된다.
     */
    private MainRoom createMainRoom(Map<DemoFakeMember, User> fakes, Map<DemoFakeMember, String> photoKeys,
                                    LocalDateTime now) {
        LocalDate today = Round.dateOf(now);
        Map<DemoFakeMember, RoomMember> members = createRoom(RoomGoal.ETC, fakes, moktakJoinedAt(now).minusMinutes(1), today);
        RoomMember owner = members.get(DemoFakeMember.C);
        Room room = owner.getRoom();
        room.assignOwner(owner.getId());
        owner.issueInviteToken(inviteTokenGenerator.generate());

        Round round = roundRepository.save(Round.create(room, today));
        members.forEach((fake, member) -> {
            if (fake.result() == null) {
                return;
            }
            Certification certification = Certification.create(
                    round, member, fake.result(), fake.memo(), fake.spentAmount(), now);
            String photoKey = photoKeys.get(fake);
            if (photoKey != null) {
                certification.replaceImage(photoKey);
            }
            certificationRepository.save(certification);
            if (fake == DemoFakeMember.C) {
                // 동점이면 아쉬워요 수로 막내가 지목되게 한다 (DEMO-02 4번). 리액션 보상은 주지 않는다.
                reactionRepository.save(Reaction.create(certification, members.get(DemoFakeMember.A), ReactionType.BAD));
                reactionRepository.save(Reaction.create(certification, members.get(DemoFakeMember.B), ReactionType.BAD));
            }
        });

        members.forEach((fake, member) -> {
            List<Integer> numbers = fake.fallenNabals();
            for (int i = 0; i < numbers.size(); i++) {
                nabalLossRepository.save(NabalLoss.create(fakes.get(fake), room, today.minusDays(i + 1L), numbers.get(i)));
            }
        });
        return new MainRoom(room, owner.getInviteToken());
    }

    /**
     * 시연 방 2: 지난 회차에서 시연 계정이 지목됐고 톡톡 마감이 지나 받은 톡톡 10회가 전달된 상태다 (13번).
     * 실제 흐름(인증 → 투표 시작 → 전원 투표 → 발표)의 행을 그대로 만들고, 마감 시각을 5시간 1분 전으로 둬서 목탁 수행이 바로 열린다.
     * 결과는 본 상태라 방 2로 바꿔 투표 탭에 들어가면 바로 목탁 수행이 나온다(전시회 시연과 같음). 지금 회차는 행이 없어 인증 중이다.
     */
    private Room createMoktakRoom(User user, Slot slot, Map<DemoFakeMember, User> fakes, LocalDateTime now) {
        LocalDate previous = Round.dateOf(now).minusDays(1);
        LocalDateTime joinedAt = moktakJoinedAt(now);
        LocalDateTime certifiedAt = joinedAt.plusHours(12);

        Map<DemoFakeMember, RoomMember> fakeMembers = createRoom(RoomGoal.DELIVERY, fakes, joinedAt, previous);
        Room room = fakeMembers.get(DemoFakeMember.A).getRoom();
        RoomMember demoMember = roomMemberRepository.save(
                RoomMember.create(room, user, slot.nickname(), DEMO_ACCOUNT_COLOR, joinedAt));
        room.assignOwner(demoMember.getId());
        Round round = roundRepository.save(Round.create(room, previous));
        // 톡톡 마감이 지나도록 5시간 1분 전에 마감하되, 그 회차 투표 마감 시각(다음 날 15:00)을 넘기지 않는다 (코드리뷰 반영).
        LocalDateTime closedAt = min(now.minusHours(Round.TAP_HOURS).minusMinutes(1), round.getVoteClosesAt());
        LocalDateTime startedAt = min(Round.startOf(previous.plusDays(1)), closedAt.minusMinutes(1));
        certificationRepository.save(Certification.create(
                round, demoMember, CertificationResult.ENDURED, "오늘도 잘 참았어요", null, certifiedAt));
        fakeMembers.forEach((fake, member) -> certificationRepository.save(fake.result() == null
                ? Certification.create(round, member, CertificationResult.ENDURED, "오늘은 참았어요", null, certifiedAt)
                : Certification.create(round, member, fake.result(), fake.memo(), fake.spentAmount(), certifiedAt)));

        roundParticipantRepository.save(RoundParticipant.create(round, demoMember, true, true, 0));
        fakeMembers.values().forEach(member ->
                roundParticipantRepository.save(RoundParticipant.create(round, member, true, true, 0)));
        round.startVote(startedAt);
        voteRepository.save(Vote.create(round, demoMember, fakeMembers.get(DemoFakeMember.C)));
        fakeMembers.values().forEach(member -> voteRepository.save(Vote.create(round, member, demoMember)));
        round.announce(closedAt, RoundResultType.PICKED, demoMember);

        fakeMembers.forEach((fake, member) -> tapRepository.save(Tap.create(round, member, fake.tapCount())));
        demoMember.fillSeenResult(previous);
        fakeMembers.values().forEach(member -> member.fillSeenResult(previous));
        return room;
    }

    /** 이름은 목표 이름, 한 솥 목표 300석, 함께할 인원 4명이다 (9번). 가짜 팀원 3명을 넣는다. 방장은 부르는 쪽이 정한다. */
    private Map<DemoFakeMember, RoomMember> createRoom(RoomGoal goal, Map<DemoFakeMember, User> fakes, LocalDateTime joinedAt,
                                                       LocalDate togetherDate) {
        Room room = roomRepository.save(Room.create(goal.title(), goal, MEMBER_LIMIT, POT_GOAL));
        Map<DemoFakeMember, RoomMember> fakeMembers = new EnumMap<>(DemoFakeMember.class);
        fakes.forEach((fake, fakeUser) -> fakeMembers.put(fake, roomMemberRepository.save(
                RoomMember.create(room, fakeUser, fake.nickname(), fake.color(), joinedAt))));
        room.startTogether(togetherDate);
        return fakeMembers;
    }

    /** 회차 시작(03:00) 정각이면 그 회차 날짜에 들어온 멤버로 보여서(CERT-05 2번) 지난 회차 시작 1분 전으로 둔다. */
    private static LocalDateTime moktakJoinedAt(LocalDateTime now) {
        return Round.startOf(Round.dateOf(now).minusDays(1)).minusMinutes(1);
    }

    private static LocalDateTime min(LocalDateTime first, LocalDateTime second) {
        return first.isBefore(second) ? first : second;
    }

    private record MainRoom(Room room, String inviteToken) {
    }
}
