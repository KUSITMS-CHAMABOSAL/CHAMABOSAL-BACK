package com.chamabosal.domain.demo.service;

import com.chamabosal.domain.certification.entity.CertificationResult;
import com.chamabosal.domain.room.entity.BosalColor;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 시연 번호마다 만드는 가짜 팀원 3명(첫째 A, 둘째 B, 막내 C)과 시연 방 1의 인증 내용 (docs/spec/demo.md 공통 표).
 * 닉네임은 두 시연 방이 같다. 첫째는 시연 방 1에서 인증하지 않고 빠진 나발 6개를 가진다. 사진 원본은 S3 시연 전용 키다.
 */
public enum DemoFakeMember {
    A("뱃살좀줄여", BosalColor.PINK, null, null, null, null, 3, List.of(5, 17, 18, 23, 27, 35)),
    B("유럽여행준비해", BosalColor.PURPLE, CertificationResult.ENDURED, "오늘 올영세일이던데,\n장원영 두 명될까봐 참았다 ^^", null,
            "demo/second.jpg", 3, List.of()),
    C("폐기먹는", BosalColor.MINT, CertificationResult.FAILED, "아 징짜 지역경제홧성화해댜돼서\n어쩔숟엇ㅂ이먻음\n약간ㅅ쓴 음료수도 가티",
            80_000, "demo/youngest.jpg", 4, List.of());

    private final String nickname;
    private final BosalColor color;
    /** 시연 방 1의 인증. 인증하지 않으면 null이다. */
    private final CertificationResult result;
    private final String memo;
    private final Integer spentAmount;
    /** 인증 사진 원본의 S3 키. 리셋마다 새 키로 복사해 쓴다 (DEMO-01 12번). 사진이 없으면 null. */
    private final String photoSourceKey;
    /** 시연 방 2에서 시연 계정에게 보낸 톡톡 수. 합계 10회 (DEMO-01 13번). */
    private final int tapCount;
    /** 리셋 때 다시 넣는 빠진 나발 번호 (DEMO-01 7번). */
    private final List<Integer> fallenNabals;

    DemoFakeMember(String nickname, BosalColor color, CertificationResult result, String memo, Integer spentAmount,
                   String photoSourceKey, int tapCount, List<Integer> fallenNabals) {
        this.nickname = nickname;
        this.color = color;
        this.result = result;
        this.memo = memo;
        this.spentAmount = spentAmount;
        this.photoSourceKey = photoSourceKey;
        this.tapCount = tapCount;
        this.fallenNabals = fallenNabals;
    }

    public String tossAnonKey(int slotNumber) {
        return DemoSettings.FAKE_KEY_PREFIX + slotNumber + "-" + name();
    }

    /** 가짜 팀원의 토스 식별키(`demo-{번호}-{A|B|C}`)에서 누구인지 읽는다. 가짜 팀원이 아니면 비어 있다. */
    public static Optional<DemoFakeMember> fromTossAnonKey(String tossAnonKey) {
        if (tossAnonKey == null || !tossAnonKey.startsWith(DemoSettings.FAKE_KEY_PREFIX)) {
            return Optional.empty();
        }
        String role = tossAnonKey.substring(tossAnonKey.lastIndexOf('-') + 1);
        return Arrays.stream(values()).filter(member -> member.name().equals(role)).findFirst();
    }

    public String nickname() {
        return nickname;
    }

    public BosalColor color() {
        return color;
    }

    public CertificationResult result() {
        return result;
    }

    public String memo() {
        return memo;
    }

    public Integer spentAmount() {
        return spentAmount;
    }

    public int tapCount() {
        return tapCount;
    }

    public String photoSourceKey() {
        return photoSourceKey;
    }

    public List<Integer> fallenNabals() {
        return fallenNabals;
    }
}
