package com.chamabosal.domain.demo.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record DemoResetResponse(
        @Schema(description = "시연 방 1 (메인 촬영) ID")
        Long mainRoomId,

        @Schema(description = "시연 방 2 (목탁 촬영) ID")
        Long moktakRoomId,

        @Schema(description = "시연 방 1 초대 토큰. 리셋마다 바뀐다")
        String inviteToken,

        @Schema(description = "시연 방 1 초대 링크. 시연 폰에서 열어 시연 계정이 들어온다", example = "intoss://chamabosal/invite?code=...")
        String inviteLink
) {

    /** 프론트 초대 링크(deepLinks.invite)와 같은 형식이다. 토큰은 URL-safe Base64라 그대로 붙인다. */
    private static final String INVITE_LINK_PREFIX = "intoss://chamabosal/invite?code=";

    public static DemoResetResponse of(Long mainRoomId, Long moktakRoomId, String inviteToken) {
        return new DemoResetResponse(mainRoomId, moktakRoomId, inviteToken, INVITE_LINK_PREFIX + inviteToken);
    }
}
