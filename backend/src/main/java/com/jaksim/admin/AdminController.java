package com.jaksim.admin;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jaksim.admin.dto.DemoSeedResult;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.fine.SettlementResult;
import com.jaksim.fine.SettlementService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 운영자 API (contracts/api.md "운영자"). 화면 없음. X-Admin-Key 검사는 AdminKeyFilter가 한다.
 * 바깥(Nginx)에서는 막혀 있고, 서버 안에서 http://localhost:8080 으로 직접 부른다.
 */
@Tag(name = "운영자", description = "서버 안에서만 부른다. 요청 헤더 X-Admin-Key가 환경 변수 ADMIN_KEY와 같아야 하고, 다르면 403")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

	private final DemoSeedService demoSeedService;
	private final SettlementService settlementService;

	public AdminController(DemoSeedService demoSeedService, SettlementService settlementService) {
		this.demoSeedService = demoSeedService;
		this.settlementService = settlementService;
	}

	@Operation(summary = "정산 실행",
			description = "모든 그룹을 지정한 날짜까지 정산한다(FR-038). 각 그룹은 정산이 끝난 다음 날부터 정산하므로 여러 번 불러도 결과가 같다. "
					+ "date가 오늘이거나 그 뒤면 400 SETTLE_DATE_NOT_PAST, 없거나 형식이 틀리면 400 INVALID_INPUT")
	@Parameter(name = AdminKeyFilter.HEADER, in = ParameterIn.HEADER, required = true, description = "운영자 키(ADMIN_KEY)")
	@PostMapping("/settle")
	public SettlementResult settle(@Parameter(description = "이 날짜까지 정산한다(YYYY-MM-DD, 어제 이전)", example = "2026-11-24")
	@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return settlementService.settleThrough(date);
	}

	@Operation(summary = "시연 데이터 다시 만들기",
			description = "시연용 계정(가상 구성원 4명과 시연자 demo)과 그 계정들의 그룹을 지우고 처음 상태로 다시 만든다. "
					+ "기간은 오늘-14 ~ 오늘+7, 하루 벌금 1,000원, 상한 5,000원. 방장은 가상 구성원이고 시연자는 일반 구성원이다. "
					+ "벌금은 정산 함수로 만든다. unsettledDays가 0이면 어제까지 정산한 상태, N이면 최근 N일(오늘-N ~ 어제)을 정산하지 않은 상태다. "
					+ "계정 비밀번호는 환경 변수 DEMO_PASSWORD이며 응답에 담지 않는다(비어 있으면 500)")
	@Parameter(name = AdminKeyFilter.HEADER, in = ParameterIn.HEADER, required = true, description = "운영자 키(ADMIN_KEY)")
	@PostMapping("/demo-seed")
	public DemoSeedResult demoSeed(@Parameter(description = "정산하지 않고 남겨 둘 최근 날 수. 0~5", example = "0")
	@RequestParam(defaultValue = "0") int unsettledDays) {
		if (unsettledDays < 0 || unsettledDays > DemoSeedService.MAX_UNSETTLED_DAYS) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "unsettledDays는 0~5여야 해요.");
		}
		return demoSeedService.seed(unsettledDays);
	}

}
