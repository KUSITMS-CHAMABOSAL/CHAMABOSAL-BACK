package com.chamabosal.domain.demo.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record DemoResetResponse(
        @Schema(description = "시연 방 1 (메인 촬영) ID")
        Long mainRoomId,

        @Schema(description = "시연 방 2 (목탁 촬영) ID")
        Long moktakRoomId,

        @Schema(description = "시연 방 1 초대 토큰. 초대 링크 intoss://chamabosal/invite?code={inviteToken}으로 시연 계정이 들어온다. 리셋마다 바뀐다")
        String inviteToken
) {
}
