package com.chamabosal.domain.certification.service;

import com.chamabosal.domain.certification.dto.request.CertificationCreateRequest;
import com.chamabosal.domain.certification.dto.request.CertificationUpdateRequest;
import com.chamabosal.domain.certification.dto.response.CertificationCreateResponse;
import com.chamabosal.domain.certification.dto.response.CertificationDeleteResponse;
import com.chamabosal.domain.certification.dto.response.CertificationUpdateResponse;
import com.chamabosal.domain.certification.entity.Certification;
import com.chamabosal.domain.certification.entity.CertificationLock;
import com.chamabosal.domain.certification.entity.CertificationResult;
import com.chamabosal.domain.certification.photo.CertificationPhotoService;
import com.chamabosal.domain.certification.photo.PreparedPhoto;
import com.chamabosal.domain.certification.repository.CertificationRepository;
import com.chamabosal.domain.pot.entity.PotReason;
import com.chamabosal.domain.pot.service.PotService;
import com.chamabosal.domain.rice.entity.RiceReason;
import com.chamabosal.domain.rice.entity.RiceRefType;
import com.chamabosal.domain.rice.service.RiceService;
import com.chamabosal.domain.room.entity.Room;
import com.chamabosal.domain.room.entity.RoomMember;
import com.chamabosal.domain.room.repository.RoomMemberRepository;
import com.chamabosal.domain.room.repository.RoomRepository;
import com.chamabosal.domain.user.repository.UserRepository;
import com.chamabosal.domain.round.entity.Round;
import com.chamabosal.domain.round.repository.RoundRepository;
import com.chamabosal.domain.vote.service.VoteStartService;
import com.chamabosal.global.common.exception.BaseErrorCode;
import com.chamabosal.global.common.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class CertificationService {

    private static final int MEMO_MAX_LENGTH = 50;
    private static final int SPENT_AMOUNT_MAX = 999_999;
    private static final String MEMO_MESSAGE = "한 줄 기록은 1~50자예요.";
    private static final String SPENT_AMOUNT_MESSAGE = "못 참았으면 쓴 금액을 1~999,999원으로 입력해 주세요.";

    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoundRepository roundRepository;
    private final CertificationRepository certificationRepository;
    private final VoteStartService voteStartService;
    private final CertificationPhotoService certificationPhotoService;
    private final RiceService riceService;
    private final PotService potService;
    private final Clock clock;

    /** 방 행 락 안에서 확인하고 저장해서, 같은 방의 중복 인증과 회차 행 중복 생성을 막는다. 나가기(ROOM-07)와 같은 락이다. */
    @Transactional
    public CertificationCreateResponse create(Long userId, Long roomId, CertificationCreateRequest request, PreparedPhoto photo,
                                              LocalDateTime now) {
        // 회차는 요청을 받은 시각(now)으로 정한다. 사진 복사나 락을 기다리다 03:00을 넘겨도 회차가 바뀌지 않게
        // 호출하는 쪽이 사진을 옮기기 전에 읽어 넘긴다 (CERT-01 7번).
        validateMemo(request.memo());
        validateSpentAmount(request.result(), request.spentAmount());

        Room room = roomRepository.findWithLockById(roomId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BaseException(BaseErrorCode.ROOM_NOT_FOUND));
        // 현재 멤버는 한 번만 읽어 나 찾기·공양미 인원·투표 시작 판단에 같이 쓴다. 모두 같은 방 행 락 안이라 바뀌지 않는다.
        List<RoomMember> members = roomMemberRepository.findByRoom_IdAndLeftAtIsNull(roomId);
        RoomMember me = members.stream()
                .filter(member -> member.getUser() != null && userId.equals(member.getUser().getId()))
                .findFirst()
                .orElseThrow(() -> new BaseException(BaseErrorCode.NOT_ROOM_MEMBER));

        LocalDate roundDate = Round.dateOf(now);
        List<Round> recent = roundRepository.findTop2ByRoom_IdAndRoundDateLessThanEqualOrderByRoundDateDesc(roomId, roundDate);
        Optional<Round> found = recent.stream().filter(round -> round.getRoundDate().equals(roundDate)).findFirst();
        Optional<Round> previous = recent.stream().filter(round -> round.getRoundDate().isBefore(roundDate)).findFirst();
        if (found.isPresent()
                && certificationRepository.existsByRound_IdAndMember_IdAndDeletedAtIsNull(found.get().getId(), me.getId())) {
            throw new BaseException(BaseErrorCode.ALREADY_CERTIFIED);
        }
        if (!isOpen(found, () -> previous)) {
            throw new BaseException(BaseErrorCode.CERTIFICATION_NOT_OPEN);
        }
        // 사진 키는 다른 확인을 모두 통과한 뒤 마지막에 본다 (CERT-01 예외).
        photo.checkValid();

        Round round = found.orElseGet(() -> roundRepository.save(Round.create(room, roundDate)));
        Certification certification = certificationRepository.save(Certification.create(
                round, me, request.result(), request.memo(), request.spentAmount(), now));
        if (photo.hasPhoto()) {
            certification.replaceImage(photo.key());
        }
        int riceEarned = riceService.accrueForNew(room, me, members.size(), RiceReason.CERTIFICATION,
                RiceRefType.CERTIFICATION, certification.getId(), RiceService.CERTIFICATION_REWARD);
        int potEarned = potService.accrue(room, me, PotReason.CERTIFICATION, certification.getId(), riceEarned);
        // 마지막 인증이면 같은 락 안에서 투표를 시작한다 (CERT-01 9번).
        boolean isVoteStarted = voteStartService.startIfAllCertified(round, members, now);
        return CertificationCreateResponse.from(certification, riceEarned, potEarned, isVoteStarted);
    }

    /**
     * 수정은 등록과 같은 입력 기준으로 통째로 바꾸고 공양미를 다시 주지 않는다 (CERT-02).
     * 인증 ID로 방 ID만 먼저 읽고 방 행 락을 잡는다. REPEATABLE READ면 락 전 조회가 스냅샷을 고정해
     * 락 뒤에도 투표 시작 전 상태를 보므로 READ COMMITTED로 읽는다 (VoteSubmitService와 같은 이유).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CertificationUpdateResponse update(Long userId, Long certificationId, CertificationUpdateRequest request,
                                              PreparedPhoto photo) {
        validateMemo(request.memo());
        validateSpentAmount(request.result(), request.spentAmount());
        validatePhotoChoice(request);

        Certification certification = findWithLock(certificationId);
        if (certification.isDeleted()) {
            throw new BaseException(BaseErrorCode.CERTIFICATION_NOT_FOUND);
        }
        checkMine(userId, certification);
        LocalDateTime now = LocalDateTime.now(clock);
        checkNotLocked(certification, now);
        photo.checkValid();
        certification.update(request.result(), request.memo(), request.spentAmount());
        // 바꾸거나 지운 기존 사진은 커밋 뒤에 지운다 (CERT-02 9번, CERT-04 11번).
        String removed = photo.hasPhoto() ? certification.replaceImage(photo.key())
                : request.isImageKept() ? null : certification.removeImage(now);
        if (removed != null) {
            certificationPhotoService.deleteAfterCommit(removed);
        }
        return CertificationUpdateResponse.from(certification, certificationPhotoService.viewUrl(certification));
    }

    /** 삭제하면 그 인증으로 받은 공양미를 회수한다 (CERT-02 5번, RICE-02). 이미 삭제한 내 인증이면 잠금과 상관없이 성공이다 (CERT-02 12번). */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CertificationDeleteResponse delete(Long userId, Long certificationId) {
        // 회수가 사용자 전체 잔액을 읽어 0석에서 멈추므로, 구매·나가기와 같은 순서(사용자 → 방)로 사용자 행 락을 먼저 잡는다 (RICE-02 5번).
        userRepository.findWithLockById(userId);
        Certification certification = findWithLock(certificationId);
        checkMine(userId, certification);
        if (certification.isDeleted()) {
            return new CertificationDeleteResponse(0, 0);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        checkNotLocked(certification, now);
        certification.delete(now);
        String removed = certification.removeImage(now);
        if (removed != null) {
            certificationPhotoService.deleteAfterCommit(removed);
        }
        int riceRecalled = riceService.recallCertification(certification.getMember(), certificationId);
        int potRecalled = potService.recallCertification(certification.getMember(), certificationId);
        return new CertificationDeleteResponse(riceRecalled, potRecalled);
    }

    /** 기존 사진 유지 여부는 필수이고, 새 사진과 유지를 함께 보내면 입력값 오류다 (CERT-02 10번). */
    private static void validatePhotoChoice(CertificationUpdateRequest request) {
        if (request.imageKey() != null && request.isImageKept()) {
            throw BaseException.withField(BaseErrorCode.INVALID_REQUEST,
                    "새 사진을 보내면 기존 사진을 유지할 수 없어요.", "isImageKept");
        }
    }

    /** 방 행 락을 잡은 뒤에 인증을 읽는다. 없는 인증이면 CERT_002. */
    private Certification findWithLock(Long certificationId) {
        Long roomId = certificationRepository.findRoomIdByCertificationId(certificationId)
                .orElseThrow(() -> new BaseException(BaseErrorCode.CERTIFICATION_NOT_FOUND));
        roomRepository.findWithLockById(roomId);
        return certificationRepository.findById(certificationId)
                .orElseThrow(() -> new BaseException(BaseErrorCode.CERTIFICATION_NOT_FOUND));
    }

    /** 방에서 나갔으면 그 방의 인증은 본인 인증으로 보지 않는다. 다시 들어오면 같은 멤버 행이라 다시 본인이다. */
    private void checkMine(Long userId, Certification certification) {
        Long roomId = certification.getRound().getRoom().getId();
        boolean isMine = roomMemberRepository.findByRoom_IdAndUser_IdAndLeftAtIsNull(roomId, userId)
                .map(me -> me.getId().equals(certification.getMember().getId()))
                .orElse(false);
        if (!isMine) {
            throw new BaseException(BaseErrorCode.NOT_MY_CERTIFICATION);
        }
    }

    private void checkNotLocked(Certification certification, LocalDateTime now) {
        CertificationLock lock = certification.lockAt(now);
        if (lock == CertificationLock.EDIT_TIME_OVER) {
            throw new BaseException(BaseErrorCode.CERTIFICATION_EDIT_TIME_OVER);
        }
        if (lock == CertificationLock.VOTE_STARTED) {
            throw new BaseException(BaseErrorCode.CERTIFICATION_VOTE_STARTED);
        }
    }

    /**
     * 이전 회차 투표가 끝났거나 이전 회차가 없으면 열린다 (CERT-01 8번).
     * 그 회차가 이미 투표를 시작했으면 투표 시작 뒤 들어온 멤버라 다음 회차를 기다린다.
     * 오늘 탭(ROOM-02 14번)의 인증 열림 여부도 이 기준을 그대로 쓴다.
     */
    @Transactional(readOnly = true)
    public boolean isOpen(Long roomId, LocalDate roundDate, Optional<Round> round) {
        return isOpen(round, () -> roundRepository.findFirstByRoom_IdAndRoundDateBeforeOrderByRoundDateDesc(roomId, roundDate));
    }

    /** 그날 회차가 이미 인증 중이 아니면 이전 회차는 읽지 않는다. */
    private static boolean isOpen(Optional<Round> round, Supplier<Optional<Round>> previous) {
        if (round.isPresent() && !round.get().isCertifying()) {
            return false;
        }
        return previous.get().map(Round::isVoteFinished).orElse(true);
    }

    /** 이모지도 한 글자로 세도록 코드포인트로 센다 (DB VARCHAR(50)과 같은 기준). 띄어쓰기만 있으면 비어 있는 것으로 본다. */
    private void validateMemo(String memo) {
        if (memo.isBlank() || memo.codePointCount(0, memo.length()) > MEMO_MAX_LENGTH) {
            throw BaseException.withField(BaseErrorCode.INVALID_REQUEST, MEMO_MESSAGE, "memo");
        }
    }

    /** ENDURED의 금액은 화면에서 보낼 일이 없어 확인하지 않고 저장하지도 않는다. */
    private void validateSpentAmount(CertificationResult result, Integer spentAmount) {
        if (result == CertificationResult.FAILED
                && (spentAmount == null || spentAmount < 1 || spentAmount > SPENT_AMOUNT_MAX)) {
            throw BaseException.withField(BaseErrorCode.INVALID_REQUEST, SPENT_AMOUNT_MESSAGE, "spentAmount");
        }
    }
}
