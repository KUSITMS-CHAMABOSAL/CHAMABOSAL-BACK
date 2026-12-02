package com.chamabosal.domain.vote.controller;

import com.chamabosal.domain.vote.dto.request.VoteSubmitRequest;
import com.chamabosal.domain.vote.dto.response.VoteSubmitResponse;
import com.chamabosal.domain.vote.dto.response.VoteTabStatusResponse;
import com.chamabosal.domain.vote.service.VoteSubmitService;
import com.chamabosal.domain.vote.service.VoteTabStatusService;
import com.chamabosal.global.common.response.ErrorResponse;
import com.chamabosal.global.common.response.Response;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
@Tag(name = "[VOTE] 투표 API", description = "투표 제출·투표 탭 상태(후보 포함)")
public class VoteController {

    private final VoteSubmitService voteSubmitService;
    private final VoteTabStatusService voteTabStatusService;
    private final Clock clock;

    @PostMapping("/rounds/{roundId}/votes")
    @Operation(summary = "투표 제출 (VOTE-03)",
            description = "후보 또는 \"오늘은 모두 보살\"에 투표합니다. 방 인원이 2명 이상이면 개인 공양미 5석(riceEarned)을 받고 한 솥에도 5석(potEarned)이 들어갑니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "제출 성공"),
            @ApiResponse(responseCode = "400", description = "COMMON_002 입력값 오류",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403",
                    description = "ROOM_002 이 방 멤버가 아님 / VOTE_002 명단 밖 / VOTE_003 투표권 없음",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ROUND_001 없는 회차",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409",
                    description = "VOTE_001 투표 중 아님 / VOTE_004 이미 투표함",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Response<VoteSubmitResponse>> submit(
            @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long roundId,
            @RequestBody @Valid VoteSubmitRequest request
    ) {
        // 마감은 받은 시각으로 판단한다 (VOTE-03 11번). 락을 기다리다 15:00을 넘겨도 15:00 전에 받았으면 받는다.
        LocalDateTime receivedAt = LocalDateTime.now(clock);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Response.created("투표했어요.", voteSubmitService.submit(userId, roundId, request, receivedAt)));
    }

    @GetMapping("/rooms/{roomId}/vote")
    @Operation(summary = "투표 탭 상태 (VOTE-05)", description = "사용자와 방의 상황에 맞는 투표 탭 상태를 반환합니다. 결과를 본 뒤 톡톡을 보낼 수 있으면 TAP(tapClosesAt), 지목된 본인이 목탁 수행을 해야 하면 MOKTAK(moktakCount)입니다. 순서: 투표 중 → RESULT_UNSEEN → TAP → MOKTAK → UNDER_THREE → RESULT_SEEN·BEFORE_FIRST_VOTE")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "403", description = "ROOM_002 이 방 멤버가 아님",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ROOM_005 없거나 삭제된 방",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Response<VoteTabStatusResponse>> getStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long roomId
    ) {
        return ResponseEntity.ok(Response.ok(voteTabStatusService.getStatus(userId, roomId)));
    }
}
